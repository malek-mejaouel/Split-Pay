"""FastAPI entry point for the notification service.

The inbox is per-user: every endpoint resolves the caller to its SplitPay
profile UUID and only ever touches that user's rows.

Endpoints (all require an authenticated caller):
    GET    /api/notifications          -> my notifications (newest first)
    GET    /api/notifications/badge    -> {unread: n}
    PATCH  /api/notifications/{id}/read -> mark one as read
    POST   /api/notifications/read-all  -> mark all as read
    POST   /api/notifications           -> create one for myself (tests/replay)
"""

import json
import logging
from contextlib import asynccontextmanager
from typing import List
from uuid import UUID

import py_eureka_client.eureka_client as eureka_client
from fastapi import Depends, FastAPI, HTTPException
from sqlalchemy.orm import Session

from .auth import get_current_user_id
from .config import settings
from .consumer import EventConsumer
from .database import Base, engine, get_db
from .models import Notification
from .schemas import (
    CreateNotificationRequest,
    NotificationBadge,
    NotificationResponse,
    serialize,
)

logging.basicConfig(level=logging.INFO)
logger = logging.getLogger("notification-service")

# UI filter tab -> notification types it contains.
FILTER_TYPES = {
    "payments": {"PAYMENT"},
    "reminders": {"REMINDER"},
}


def _init_db() -> None:
    """Create tables on startup. Idempotent (CREATE TABLE IF NOT EXISTS via SQLAlchemy)."""
    Base.metadata.create_all(bind=engine)
    logger.info("Database tables ensured")


async def _register_eureka() -> None:
    if not settings.eureka_enabled:
        logger.info("Eureka registration disabled")
        return
    try:
        await eureka_client.init_async(
            eureka_server=settings.eureka_server,
            app_name=settings.app_name,
            instance_host=settings.instance_host,
            instance_port=settings.server_port,
            instance_ip=settings.instance_ip,
            status_page_url=f"http://{settings.instance_host}:{settings.server_port}/health",
        )
        logger.info("Registered with Eureka as %s", settings.app_name)
    except Exception as exc:  # pragma: no cover - eureka is best-effort at startup
        logger.warning("Could not register with Eureka (will retry later): %s", exc)


_consumer = EventConsumer()


@asynccontextmanager
async def lifespan(app: FastAPI):
    _init_db()
    await _register_eureka()
    await _consumer.start()
    try:
        yield
    finally:
        await _consumer.stop()
        if settings.eureka_enabled:
            try:
                await eureka_client.stop_async()
            except Exception:
                pass


app = FastAPI(title="SplitPay Notification Service", lifespan=lifespan)


@app.get("/health")
def health():
    return {"status": "UP"}


@app.get("/api/notifications", response_model=List[NotificationResponse])
def list_notifications(
    filter: str = "all",
    db: Session = Depends(get_db),
    user_id: str = Depends(get_current_user_id),
):
    query = db.query(Notification).filter(Notification.user_id == user_id)
    types = FILTER_TYPES.get(filter)
    if types:
        query = query.filter(Notification.type.in_(types))
    rows = query.order_by(Notification.created_at.desc()).all()
    return [serialize(row) for row in rows]


@app.get("/api/notifications/badge", response_model=NotificationBadge)
def badge(
    db: Session = Depends(get_db),
    user_id: str = Depends(get_current_user_id),
):
    unread = (
        db.query(Notification)
        .filter(Notification.user_id == user_id, Notification.is_read.is_(False))
        .count()
    )
    return NotificationBadge(unread=unread)


@app.patch("/api/notifications/{notification_id}/read", response_model=NotificationResponse)
def mark_read(
    notification_id: UUID,
    db: Session = Depends(get_db),
    user_id: str = Depends(get_current_user_id),
):
    row = (
        db.query(Notification)
        .filter(Notification.id == str(notification_id), Notification.user_id == user_id)
        .first()
    )
    if not row:
        raise HTTPException(status_code=404, detail="Notification not found")
    row.is_read = True
    db.commit()
    db.refresh(row)
    return serialize(row)


@app.post("/api/notifications/read-all", response_model=NotificationBadge)
def mark_all_read(
    db: Session = Depends(get_db),
    user_id: str = Depends(get_current_user_id),
):
    db.query(Notification).filter(
        Notification.user_id == user_id, Notification.is_read.is_(False)
    ).update({Notification.is_read: True}, synchronize_session=False)
    db.commit()
    return NotificationBadge(unread=0)


@app.post("/api/notifications", response_model=NotificationResponse, status_code=201)
def create_notification(
    request: CreateNotificationRequest,
    db: Session = Depends(get_db),
    user_id: str = Depends(get_current_user_id),
):
    """Create a notification for the caller (used by tests / event replay)."""
    row = Notification(
        user_id=user_id,
        type=request.type,
        title=request.title,
        body=request.body,
        extra=json.dumps(request.metadata) if request.metadata else None,
    )
    db.add(row)
    db.commit()
    db.refresh(row)
    return serialize(row)
