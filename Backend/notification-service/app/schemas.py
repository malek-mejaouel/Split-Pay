"""Response schemas — mirror the Angular `AppNotification` DTO."""

from datetime import datetime
from typing import Optional
from uuid import UUID

from pydantic import BaseModel

from .models import Notification

# Presentation hints consumed by the inbox UI (emoji in the tile, colour tone).
_EMOJI_BY_TYPE = {
    "USER_SIGNUP": "🆕",
    "HOUSEHOLD_CREATED": "🏡",
    "GOAL_CREATED": "🎯",
    "GOAL_REACHED": "🏆",
}
_TONE_BY_TYPE = {
    "USER_SIGNUP": "violet",
    "HOUSEHOLD_CREATED": "green",
    "GOAL_CREATED": "amber",
    "GOAL_REACHED": "green",
}
_DEFAULT_EMOJI = "🔔"
_DEFAULT_TONE = "neutral"


class NotificationResponse(BaseModel):
    id: UUID
    type: str
    emoji: str
    tone: str
    title: str
    body: str
    occurredAt: datetime
    read: bool


class NotificationBadge(BaseModel):
    unread: int


class CreateNotificationRequest(BaseModel):
    """Internal create (used by tests / event replay)."""

    type: str
    title: str
    body: str
    metadata: Optional[dict] = None


def serialize(row: Notification) -> dict:
    """Map an ORM row to the `/api/notifications` contract."""
    return {
        "id": row.id,
        "type": row.type,
        "emoji": _EMOJI_BY_TYPE.get(row.type, _DEFAULT_EMOJI),
        "tone": _TONE_BY_TYPE.get(row.type, _DEFAULT_TONE),
        "title": row.title,
        "body": row.body,
        "occurredAt": row.created_at,
        "read": row.is_read,
    }
