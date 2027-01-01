"""Notification service (FastAPI).

Owns the per-user notification inbox.
- Reads domain events from RabbitMQ (user.registered, group.created, goal.created,
  goal.reached)
  and turns them into inbox notifications for the target user.
- Exposes /api/notifications/* to the authenticated caller (identity resolved to
  a SplitPay profile UUID via Keycloak JWT or the dev X-Dev-User header).
"""

from .config import settings
from .database import engine, Base, get_db
from . import models  # noqa: F401  (registers ORM models with Base.metadata)
from .auth import get_current_user_id
from .schemas import NotificationResponse, NotificationBadge, serialize
from .events import handle_event
from .consumer import EventConsumer

__all__ = [
    "settings", "engine", "Base", "get_db",
    "get_current_user_id",
    "NotificationResponse", "NotificationBadge", "serialize",
    "handle_event", "EventConsumer",
]
