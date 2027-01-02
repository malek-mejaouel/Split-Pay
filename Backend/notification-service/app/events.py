"""Turn domain events into per-user notifications.

Each handler receives the parsed envelope's `data` map, resolves the SplitPay
profile UUID of the recipient and returns the created ``Notification``, or
``None`` when the event carries no recipient (it is then ignored).
"""

import json
import logging
from datetime import date
from typing import Optional

from sqlalchemy.orm import Session

from .config import settings
from .models import Notification

logger = logging.getLogger("notification-service.events")

USER_SIGNUP = "USER_SIGNUP"
HOUSEHOLD_CREATED = "HOUSEHOLD_CREATED"
GOAL_CREATED = "GOAL_CREATED"
BUDGET_THRESHOLD_REACHED = "BUDGET_THRESHOLD_REACHED"
# Wallet movements: the inbox category depends on the transaction type (see schemas.py).
PAYMENT = "PAYMENT"
RECURRING_DUE = "RECURRING_DUE"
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


def handle_budget_threshold_reached(db: Session, data: dict) -> Optional[Notification]:
    """budget.threshold-reached (budget-service): alert the budget creator."""
    user_id = data.get("userId")
    if not user_id:
        logger.warning("budget.threshold-reached without a userId, ignoring")
        return None
    category = data.get("categoryName") or "a category"
    budget_name = data.get("budgetName") or "your budget"
    usage = data.get("usagePercent")
    title = "Budget threshold reached"
    body = f'"{category}" in "{budget_name}" reached its alert threshold'
    body += f" ({usage}% of the ceiling)." if usage is not None else "."
    return _save(db, str(user_id), BUDGET_THRESHOLD_REACHED, title, body, {
        "budgetId": str(data.get("budgetId")),
        "groupId": str(data.get("groupId")),
        "categoryName": data.get("categoryName"),
    })


# Title of a wallet movement, by (money added?, transaction type).
_WALLET_TITLES = {
    (True, "TOP_UP"): "Wallet topped up",
    (True, "TRANSFER"): "Money received",
    (True, "REPAYMENT"): "Debt repaid to you",
    (True, "REFUND"): "Money refunded",
    (False, "TRANSFER"): "Money sent",
    (False, "REPAYMENT"): "Debt paid",
    (False, "SAVINGS"): "Savings goal funded",
    (False, "EXPENSE"): "Expense paid",
    (False, "RECURRING"): "Recurring bill paid",
}


def _money(value, currency) -> str:
    return f"{float(value or 0):,.2f} {currency or 'TND'}"


def _wallet_movement(db: Session, data: dict, credited: bool) -> Optional[Notification]:
    user_id = data.get("userId")
    if not user_id or data.get("amount") is None:
        logger.warning("wallet movement without a userId or an amount, ignoring")
        return None
    currency = data.get("currency")
    title = _WALLET_TITLES.get((credited, data.get("type")),
                               "Money added to your wallet" if credited else "Money taken from your wallet")
    label = str(data.get("title") or "Wallet")[:200]
    body = f"{'+' if credited else '-'}{_money(data['amount'], currency)} · {label}."
    if data.get("balanceAfter") is not None:
        body += f" New balance: {_money(data['balanceAfter'], currency)}."
    return _save(db, str(user_id), PAYMENT, title, body, {
        "transactionId": str(data.get("transactionId")),
        "transactionType": data.get("type"),
        "reference": data.get("reference"),
    })


def handle_wallet_credited(db: Session, data: dict) -> Optional[Notification]:
    """wallet.credited (budget-service): money was added to the user's wallet."""
    return _wallet_movement(db, data, credited=True)


def handle_wallet_debited(db: Session, data: dict) -> Optional[Notification]:
    """wallet.debited (budget-service): money was taken from the user's wallet."""
    return _wallet_movement(db, data, credited=False)


def handle_wallet_payment_failed(db: Session, data: dict) -> Optional[Notification]:
    """wallet.payment-failed (budget-service): an expense could not be paid, nothing was taken."""
    user_id = data.get("userId")
    if not user_id:
        logger.warning("wallet.payment-failed without a userId, ignoring")
        return None
    currency = data.get("currency")
    label = str(data.get("title") or "an expense")[:200]
    body = (f'"{label}" needs {_money(data.get("amount"), currency)} but your balance is '
            f'{_money(data.get("balance"), currency)}. Nothing was taken: top up, then save the expense again.')
    return _save(db, str(user_id), PAYMENT, "Wallet payment failed", body, {
        "reference": data.get("reference"),
    })


def _due_date(value) -> Optional[date]:
    """recurring-service writes its dates as [2027, 1, 5]; ISO text is accepted too."""
    try:
        return date(*value[:3]) if isinstance(value, list) else date.fromisoformat(str(value)[:10])
    except (TypeError, ValueError):
        return None


def handle_recurring_occurrence_ready(db: Session, data: dict) -> Optional[Notification]:
    """recurring.occurrence.ready (recurring-service): a bill is about to fall due."""
    user_id = data.get("memberId")
    if not user_id:
        logger.warning("recurring.occurrence.ready without a memberId, ignoring")
        return None
    label = str(data.get("title") or "A recurring bill")[:200]
    due = _due_date(data.get("dueDate"))
    body = f'"{label}"'
    if data.get("amount") is not None:
        body += f" ({_money(data['amount'], data.get('currency'))})"
    body += f" is due on {due.strftime('%d/%m/%Y')}." if due else " is due soon."
    body += " Open Recurring to create its expense."
    return _save(db, str(user_id), RECURRING_DUE, "Recurring bill due", body, {
        "occurrenceId": str(data.get("occurrenceId")),
        "recurringId": str(data.get("recurringId")),
        "groupId": str(data.get("groupId")),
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
    "budget.threshold-reached": handle_budget_threshold_reached,
    "wallet.credited": handle_wallet_credited,
    "wallet.debited": handle_wallet_debited,
    "wallet.payment-failed": handle_wallet_payment_failed,
    "recurring.occurrence.ready": handle_recurring_occurrence_ready,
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
