"""ORM models."""

import uuid
from datetime import datetime, timezone

from sqlalchemy import Boolean, Column, DateTime, String, Text

from .database import Base


def _utcnow() -> datetime:
    return datetime.now(timezone.utc)


class Notification(Base):
    """One inbox entry, owned by a single SplitPay profile."""

    __tablename__ = "notifications"

    id = Column(String(36), primary_key=True, default=lambda: str(uuid.uuid4()))
    # SplitPay profile UUID of the recipient (the same id the events carry).
    user_id = Column(String(36), nullable=False, index=True)
    type = Column(String(40), nullable=False)
    title = Column(String(200), nullable=False)
    body = Column(String(500), nullable=False)
    # JSON string of extra fields (userId, goalId, groupId...). Nullable.
    # Python attribute avoid the reserved Declarative name "metadata".
    extra = Column("metadata", Text, nullable=True)
    is_read = Column(Boolean, nullable=False, default=False)
    created_at = Column(DateTime(timezone=True), nullable=False, default=_utcnow)
