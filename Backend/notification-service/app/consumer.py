"""RabbitMQ consumer for domain events.

Subscribes to the `splitpay.events` topic exchange for the routing keys that
produce a notification (see ROUTING_KEYS). Each handler resolves the recipient and stores a per-user inbox row.
"""

import asyncio
import json
import logging
from typing import Optional

import aio_pika

from .config import settings
from .database import session_scope
from .events import handle_event

logger = logging.getLogger("notification-service.consumer")

ROUTING_KEYS = (
    "user.registered", "group.created", "goal.created", "goal.reached", "budget.threshold-reached",
    "wallet.credited", "wallet.debited", "wallet.payment-failed",
    "recurring.occurrence.ready",
)


class EventConsumer:
    """Lifecycle wrapper around an aio-pika connection + queue consumer."""

    def __init__(self) -> None:
        self._connection: Optional[aio_pika.RobustConnection] = None
        self._channel: Optional[aio_pika.RobustChannel] = None
        self._queue: Optional[aio_pika.RobustQueue] = None
        self._stop = asyncio.Event()

    async def start(self) -> None:
        logger.info("Connecting to RabbitMQ at %s:%s", settings.rabbitmq_host, settings.rabbitmq_port)
        self._connection = await aio_pika.connect_robust(
            host=settings.rabbitmq_host,
            port=settings.rabbitmq_port,
            login=settings.rabbitmq_user,
            password=settings.rabbitmq_password,
        )
        self._channel = await self._connection.channel()
        await self._channel.set_qos(prefetch_count=10)

        exchange = await self._channel.declare_exchange(
            settings.exchange, aio_pika.ExchangeType.TOPIC, durable=True
        )
        self._queue = await self._channel.declare_queue(
            settings.queue, durable=True,
            arguments={"x-dead-letter-exchange": settings.dead_letter_exchange},
        )
        for key in ROUTING_KEYS:
            await self._queue.bind(exchange, routing_key=key)
            logger.info("Bound %s to routing key %s", settings.queue, key)

        await self._queue.consume(self._on_message)
        logger.info("Notification event consumer started")

    async def stop(self) -> None:
        self._stop.set()
        if self._connection:
            await self._connection.close()
            logger.info("Notification event consumer stopped")

    async def _on_message(self, message: aio_pika.IncomingMessage) -> None:
        async with message.process(ignore_processed=True):
            try:
                envelope = json.loads(message.body.decode("utf-8"))
            except (UnicodeDecodeError, json.JSONDecodeError) as exc:
                logger.warning("Dropping unreadable message: %s", exc)
                return

            event_type = envelope.get("type")
            data = envelope.get("data") or {}
            event_id = envelope.get("eventId")

            if event_type not in ROUTING_KEYS:
                logger.debug("Ignoring event of type %s", event_type)
                return

            try:
                with session_scope() as db:
                    notification = handle_event(db, event_type, data)
                    # Read ORM attributes while the session is still open: the
                    # instance is detached (and its attributes expired) once the
                    # ``with`` block exits.
                    if notification:
                        logger.info(
                            "Created notification %s from event %s (%s)",
                            notification.id, event_id, event_type,
                        )
            except Exception as exc:  # pragma: no cover - defensive
                logger.exception(
                    "Failed to process event %s (%s): %s", event_id, event_type, exc
                )
                # Re-queue once by re-raising; let DLX deal with poison messages.
                raise
