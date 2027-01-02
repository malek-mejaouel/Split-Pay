"""Response schemas — mirror the Angular `AppNotification` DTO."""

import json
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
    "BUDGET_THRESHOLD_REACHED": "📊",
    "PAYMENT": "💸",
    "RECURRING_DUE": "🔁",
    "GOAL_REACHED": "🏆",
}
_TONE_BY_TYPE = {
    "USER_SIGNUP": "violet",
    "HOUSEHOLD_CREATED": "green",
    "GOAL_CREATED": "amber",
    "BUDGET_THRESHOLD_REACHED": "amber",
    "PAYMENT": "green",
    "RECURRING_DUE": "violet",
    "GOAL_REACHED": "green",
}
# Inbox tab of each notification type.
_CATEGORY_BY_TYPE = {
    "USER_SIGNUP": "account",
    "HOUSEHOLD_CREATED": "households",
    "GOAL_CREATED": "savings",
    "GOAL_REACHED": "savings",
    "BUDGET_THRESHOLD_REACHED": "budgets",
    "RECURRING_DUE": "recurring",
}
# A wallet movement goes with what it paid for; top-ups, transfers and refunds stay in "wallet".
_CATEGORY_BY_TRANSACTION = {
    "EXPENSE": "expenses",
    "REPAYMENT": "debts",
    "SAVINGS": "savings",
    "RECURRING": "recurring",
}
_DEFAULT_EMOJI = "🔔"
_DEFAULT_TONE = "neutral"


class NotificationResponse(BaseModel):
    id: UUID
    type: str
    category: str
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


def category_of(row: Notification) -> str:
    if row.type != "PAYMENT":
        return _CATEGORY_BY_TYPE.get(row.type, "account")
    try:
        metadata = json.loads(row.extra or "{}")
    except ValueError:
        metadata = {}
    return _CATEGORY_BY_TRANSACTION.get(metadata.get("transactionType"), "wallet")


def serialize(row: Notification) -> dict:
    """Map an ORM row to the `/api/notifications` contract."""
    return {
        "id": row.id,
        "type": row.type,
        "category": category_of(row),
        "emoji": _EMOJI_BY_TYPE.get(row.type, _DEFAULT_EMOJI),
        "tone": _TONE_BY_TYPE.get(row.type, _DEFAULT_TONE),
        "title": row.title,
        "body": row.body,
        "occurredAt": row.created_at,
        "read": row.is_read,
    }
