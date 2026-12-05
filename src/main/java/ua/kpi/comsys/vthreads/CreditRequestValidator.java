package ua.kpi.comsys.vthreads;

import java.math.BigDecimal;

/**
 * Сувора валідація запиту згідно з матрицею допустимих значень.
 */
final class CreditRequestValidator {

    private static final BigDecimal MIN_AMOUNT = new BigDecimal("1000.00");
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("1000000.00");
    private static final int MIN_TERM = 1;
    private static final int MAX_TERM = 120;

    private CreditRequestValidator() {
    }

    static void validate(CreditRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request cannot be null");
        }
        String taxId = request.taxId();
        if (taxId == null || !taxId.matches("\\d{10}")) {
            throw new IllegalArgumentException("taxId must consist of exactly 10 digits");
        }
        BigDecimal amount = request.requestedAmount();
        if (amount == null || amount.compareTo(MIN_AMOUNT) < 0 || amount.compareTo(MAX_AMOUNT) > 0) {
            throw new IllegalArgumentException("requestedAmount must be in range [1000.00, 1000000.00]");
        }
        int term = request.termMonths();
        if (term < MIN_TERM || term > MAX_TERM) {
            throw new IllegalArgumentException("termMonths must be in range [1, 120]");
        }
    }
}
