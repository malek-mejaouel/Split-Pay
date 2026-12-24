package com.splitpay.expense.dto;

import java.math.BigDecimal;

/** Total des depenses d'un groupe pour une categorie. */
public record CategoryStat(String category, BigDecimal total, Long count) {
}
