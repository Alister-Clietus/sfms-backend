package com.sfms.config.entity;


public enum ConfigParameterKey {
    MAX_SCHOLARSHIP_DISBURSEMENT_LIMIT,
    FISCAL_YEAR_BUDGET_CAP,
    APPLICATION_LATE_FEE_PENALTY,
    CONTRIBUTION_RATE,
    CYCLE_START_MONTH_DAY // Stored as MM.DD in BigDecimal (e.g., 10.01 for October 1st)
}