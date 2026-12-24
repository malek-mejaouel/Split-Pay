package tn.esprit.splitpay.settlement.service;

/** Filter for GET /debts?role=: debts where I am the debtor, or the creditor. */
public enum DebtRole {
    DEBTOR, CREDITOR
}
