# Manual testing guide: Settlement-Service

How to go through every feature yourself, with what you should see at each step.

## 1. Start everything

| What | How | Check |
|---|---|---|
| MariaDB | Windows service `MariaDB`, starts with Windows | — |
| RabbitMQ | Windows service `RabbitMQ`, starts with Windows | http://localhost:15672 (guest / guest) |
| Settlement | IntelliJ → run **SettlementService (MariaDB + dev tools)**, or in a terminal: `.\mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=dev"` | log ends with `Started SettlementServiceApplication` |

Then open **http://localhost:8084/**: the test console. The header shows **dev tools on** (green).

> The `dev` profile is TEMPORARY. It adds a fake Wallet, a fake Expense and an event log (`/dev/**`) so you can test
> flows that need your teammates' services. Settlement still talks to them through its real Feign clients and real
> RabbitMQ queues. Without `dev`, the console still works, but wallet repayments return 503 and the dev panel is hidden.

The `dev` profile also switches Eureka off, so the log stays readable. (Without `dev`, "Connection refused … 8761"
warnings only mean no Eureka server is running locally; they are harmless.)

### How the console works

* **Acting as user** (top left) is who you are. Every call sends `X-User-Id` with that id, the way the Gateway will
  later. Switch users to play the debtor, then the creditor.
* **Group** (default 10) is the group you are looking at.
* **Requests & responses** (bottom right) lists every call with its HTTP status and JSON. Use it to check error codes.
* Users: 1 Amira, 2 Bilel, 3 Chahd, 4 Dhia, 5 Emna. They are just ids; Settlement does not manage users.

Other tools: Swagger UI (http://localhost:8084/swagger-ui.html), the IntelliJ request file `http/settlement.http`,
the RabbitMQ UI (queues `settlement.*`), and the database:
`& "C:\Program Files\MariaDB 11.8\bin\mariadb.exe" -u settlement -psettlement settlement_db`, then `SELECT * FROM debt;`.

---

## 2. Scenarios

Tick them off as you go. "→" is what you should see.

### A. Debt CRUD (Phase 2)

1. As **user 1**, create a debt: debtor user 2, amount 100, description "Dinner".
   → 201, the debt appears in *My debts*: "User 2 owes **me**", `PENDING`, due in 30 days.
2. Click it. → Detail shows original 100, remaining 100, payable 100.
3. Change the description and due date, then click *Save changes*. → 200, values updated.
4. Change the amount to 120 and save. → original = remaining = 120 (allowed: manual debt, no completed repayment).
5. Switch to **user 2**. → The same debt shows "**I** owe User 1"; no *Manage* section (only the creditor edits).
6. Switch to **user 3** and click the debt. → **403**: only the debtor or creditor can see it.
7. Back as **user 1**, create a debt with amount 0. → **400** (log shows `originalAmount: must be greater than 0`).
8. As user 1, create a debt where the debtor is user 1. → **400** "Debtor and creditor must be different".
9. Create another debt (user 2, 50) and click *Cancel (forgive) debt*. → `CANCELLED`. Click it again. → **409**.

### B. Cash repayments (Phase 3)

Use the 120 debt from A (or a fresh 100 one).

1. As **user 2** (debtor), repay 40 with method CASH. → 201, repayment `PENDING`, debt still `PENDING`,
   **payable** drops to remaining − 40 (the pending 40 is held back).
2. As user 2, *Change amount* on that repayment to 50. → 200, amount 50. (Only while PENDING, only CASH.)
3. As **user 1** (creditor), click *Confirm*. → repayment `COMPLETED`, debt `PARTIALLY_PAID`, remaining reduced.
4. As user 2, try to repay more than the remaining amount. → **409** "exceeds the payable amount".
5. As user 2, create a cash repayment of 10, then *Cancel* it. → `CANCELLED`, payable goes back up.
6. As user 2, repay 10 cash; as user 1, *Reject* it. → `FAILED`, reason `REJECTED_BY_CREDITOR`, debt unchanged.
7. As user 2, make two pending cash repayments whose total exceeds the remaining amount. → the second gets **409**.
8. As user 2, click *Double-click test*. → toast "same repayment #N": the same idempotencyKey never pays twice.
9. As user 2, try *Change amount* on a COMPLETED repayment (use the request log or Swagger: `PATCH /repayments/{id}`). → **409**.
10. Pay the rest in cash; as user 1, confirm. → debt `SETTLED`, remaining 0, settled date filled. Nothing can change any more.

### C. Balance and internal endpoint (Phase 4)

1. As user 2, look at *My position in the group*. → "I owe" = sum of remaining on your open debts in group 10; net is negative.
2. As user 1. → "owed to me" = the same amount; net is positive.
3. On a debt with a pending cash repayment, the detail line "internal endpoint: pending …, payable …" comes from
   `GET /internal/debts/{id}/payable`, the endpoint Wallet calls. Open it in the browser too: no user header needed.

### D. Wallet repayments: the four outcomes (Phase 5 + 6)

In *Dev tools*, choose how the fake Wallet answers, then as **user 2** repay a debt with method **WALLET**:

| Fake Wallet mode | → HTTP | → Repayment | Then |
|---|---|---|---|
| ACCEPT | **202** | `PENDING` with a `TX-…` transaction id | click **Wallet event: completed** → `COMPLETED`, debt updated. Click it again: nothing changes (idempotent). |
| ACCEPT | **202** | `PENDING` | click **Wallet event: failed** → `FAILED`, `INSUFFICIENT_FUNDS`, debt unchanged |
| REFUSE | **422** | `FAILED`, `INSUFFICIENT_FUNDS` | — |
| DOWN | **503** | `FAILED`, `WALLET_UNAVAILABLE` | — |
| SLOW | **202** after ~5 s | `PENDING`, **no** transaction id (answer lost) | the Wallet event decides: click *completed* or *failed* |

A WALLET repayment has no *Change amount* / *Cancel* buttons: the money is already in flight.
The "Wallet event" buttons publish a real `WalletTransferCompleted` / `WalletTransferFailed` message on
`wallet.exchange` in RabbitMQ; Settlement's listener consumes it from `settlement.wallet-transfer.q`.

### E. Debts from an expense (Phase 7)

1. In *Dev tools → Fake Expense*, keep payer user 1 and the four shares of 25, then click **Publish ExpenseSplitConfirmed**.
   → after a second, 3 new debts in group 10: users 2, 3 and 4 each owe user 1 25.000 (the payer's own share is skipped),
   with an expense id and the expense title as description.
2. Click **Publish** again with the **same** expense id. → still 3 debts (duplicate ignored).
3. As user 1, open one of those debts and try to change its amount. → the field is locked; through the API it is **409**
   ("belongs to Expense").
4. Tick **Expense service down**, change the expense id, publish. → no debts. The terminal shows 3 attempts, then
   RabbitMQ UI → Queues → `settlement.expense-split-confirmed.q.dlq` has 1 message. Untick the box afterwards.
5. Shares that don't add up to the total (edit the textarea, e.g. `1 25` / `2 30`, and set an amount via Swagger) go
   straight to the DLQ.

### F. Events sent to Notification (Phase 8)

Every time a debt becomes `PARTIALLY_PAID`, `SETTLED` or `OVERDUE`, *Dev tools → Events Settlement published* shows the
message exactly as it left RabbitMQ (`DebtPartiallyPaid`, `DebtSettled`, `DebtOverdue`), with the payload Notification
will receive. Each event appears **once**, and only after the database commit.

### G. Overdue (Phase 9)

1. Create a debt (user 1 → user 2), select it, click **Set selected debt's due date to yesterday**.
2. Click **Run overdue job now**. → "1 debt(s) marked OVERDUE", the debt is `OVERDUE`, and a `DebtOverdue` event appears.
3. As user 2, repay part of it in cash; as user 1, confirm. → stays `OVERDUE` (a partial payment does not clear it).
4. Pay the rest and confirm. → `SETTLED`.

In normal runs the job fires every day at 01:00 (`settlement.overdue-cron`).

### H. Group features (Phase 11)

Use a fresh group number in the header (e.g. 20) to keep things clear.

**Compensation**
1. As **user 2**, create a debt: debtor user 1, amount 50 (user 1 owes user 2 50).
2. As **user 1**, create a debt: debtor user 2, amount 30 (user 2 owes user 1 30).
3. As user 1, in *Compensation*, put the 50 debt in A and the 30 debt in B, then click **Compensate**.
   → offset 30 on both: the 50 debt is `PARTIALLY_PAID` with 20 left, the 30 debt is `SETTLED`. Each debt has a
   `COMPENSATION` repayment, already `COMPLETED`. No money moved.
4. **Send twice, same key**. → the second call returns the first result; nothing is offset twice.
5. Errors: two debts that are not opposite (e.g. user 1 owes 2, user 1 owes 3) → **400**; as user 5 → **403**;
   a cancelled or settled debt → **409**.

**Simplification**
1. In group 30: user 1 owes user 2 10, user 2 owes user 3 10 (create them as the creditors).
2. Click **Suggest transfers**. → nets: user 1 −10, user 2 0, user 3 +10; **one** transfer: user 1 pays user 3 10.
   Nothing changes in the debts (read-only).

**Reliability score**
1. Settle a debt before its due date, and another one after setting its due date to yesterday (dev tool) and settling it.
2. Click **Compute scores**. → for that debtor: settled 2, on time 1, score 50 %.

---

## 3. Reset

* Delete all test data: `DELETE FROM repayment; DELETE FROM debt;` in the MariaDB shell.
* Empty a DLQ: RabbitMQ UI → Queues → the `.dlq` queue → *Purge Messages*.
* The dev state (fake Wallet mode, fake expenses, event log) is in memory and resets when the service restarts.
