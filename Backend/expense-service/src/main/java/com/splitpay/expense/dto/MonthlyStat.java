package com.splitpay.expense.dto;

import java.math.BigDecimal;

/** Total des depenses d'un groupe pour un mois (format "2026-12"). */
public record MonthlyStat(String month, BigDecimal total, long count) {
}
