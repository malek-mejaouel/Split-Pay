"""Turn domain events into per-user notifications.

Each handler receives the parsed envelope's `data` map, resolves the SplitPay
profile UUID of the recipient and returns the created ``Notification``, or
``None`` when the event carries no recipient (it is then ignored).
"""

import json
import logging
from typing import Optional

from sqlalchemy.orm import Session

from .config import settings
from .models import Notification

logger = logging.getLogger("notification-service.events")

USER_SIGNUP = "USER_SIGNUP"
HOUSEHOLD_CREATED = "HOUSEHOLD_CREATED"
GOAL_CREATED = "GOAL_CREATED"
GOAL_REACHED = "GOAL_REACHED"


def _save(db: Session, user_id: str, type_: str, title: str, body: str,
          metadata: dict) -> Notification:
    notification = Notification(
        user_id=user_id,
        type=type_,
        title=title,
        body=body,
        extra=json.dumps(metadata) if metadata else None,
    )
    db.add(notification)
    db.commit()
    db.refresh(notification)
    return notification


def _notify_admins(db: Session, data: dict) -> int:
    """Fan a new signup out to the admin inboxes ("created users" feed).

    Returns the number of admin notifications stored. Admins are the SplitPay
    profile UUIDs listed in ``settings.admin_ids``.
    """
    new_user_id = str(data.get("userId"))
    admins = [admin for admin in settings.admin_ids if admin != new_user_id]
    if not admins:
        return 0

    name = " ".join(
        part for part in (data.get("firstName"), data.get("lastName")) if part
    ).strip()
    email = data.get("email") or "unknown email"
    who = f"{name} ({email})" if name else email

    for admin_id in admins:
        _save(db, admin_id, USER_SIGNUP, "New user registered",
              f"{who} just created a SplitPay account.", {
                  "userId": new_user_id,
                  "email": data.get("email"),
              })
    return len(admins)


def handle_user_registered(db: Session, data: dict) -> Optional[Notification]:
    user_id = data.get("userId")
    if not user_id:
        logger.warning("user.registered without a userId, ignoring")
        return None
    first_name = data.get("firstName") or ""
    title = "Welcome to SplitPay"
    body = f"Hi {first_name}! Your SplitPay account is ready." if first_name \
        else "Your SplitPay account is ready."
    notification = _save(db, str(user_id), USER_SIGNUP, title, body, {
        "userId": str(user_id),
        "email": data.get("email"),
    })
    # The same event also feeds the admins' "created users" inbox.
    _notify_admins(db, data)
    return notification


def handle_group_created(db: Session, data: dict) -> Optional[Notification]:
    user_id = data.get("ownerId")
    if not user_id:
        logger.warning("group.created without an ownerId, ignoring")
        return None
    group_name = data.get("name") or "a household"
    title = "Household created"
    body = f"You created the household \"{group_name}\"."
    return _save(db, str(user_id), HOUSEHOLD_CREATED, title, body, {
        "groupId": str(data.get("groupId")),
        "ownerId": str(user_id),
        "name": data.get("name"),
    })


def handle_goal_created(db: Session, data: dict) -> Optional[Notification]:
    user_id = data.get("userId")
    if not user_id:
        logger.warning("goal.created without a userId, ignoring")
        return None
    goal_name = data.get("name") or "a savings goal"
    target = data.get("targetAmount")
    title = "Savings goal created"
    body = f"You started the goal \"{goal_name}\""
    body += f" with a target of {target}." if target is not None else "."
    return _save(db, str(user_id), GOAL_CREATED, title, body, {
        "goalId": str(data.get("goalId")),
        "userId": str(user_id),
        "name": data.get("name"),
        "targetAmount": str(target) if target is not None else None,
    })


def handle_goal_reached(db: Session, data: dict) -> Optional[Notification]:
    user_id = data.get("userId")
    if not user_id:
        logger.warning("goal.reached without a userId, ignoring")
        return None
    goal_name = data.get("name")
    target = data.get("targetAmount")
    title = "Savings goal reached"
    # Events sent before the payload carried the goal name still read well.
    body = f"Congratulations! You reached your goal \"{goal_name}\"" if goal_name \
        else "Congratulations! You reached your savings goal"
    body += f" of {target}." if target is not None else "."
    return _save(db, str(user_id), GOAL_REACHED, title, body, {
        "goalId": str(data.get("goalId")),
        "userId": str(user_id),
        "name": goal_name,
        "targetAmount": str(target) if target is not None else None,
    })


HANDLERS = {
    "user.registered": handle_user_registered,
    "group.created": handle_group_created,
    "goal.created": handle_goal_created,
    "goal.reached": handle_goal_reached,
}


def handle_event(db: Session, event_type: str, data: dict) -> Optional[Notification]:
    handler = HANDLERS.get(event_type)
    if handler is None:
        logger.debug("No handler for event type %s, ignoring", event_type)
        return None
    try:
        return handler(db, data or {})
    except Exception as exc:  # pragma: no cover - defensive
        logger.exception("Failed to handle event %s: %s", event_type, exc)
        return None
