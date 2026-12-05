package ua.kpi.comsys.vthreads;

/**
 * Оціночне агентство (бюро). Метод assess виконує блокуючий мережевий I/O.
 */
public interface ScoringBureau {

    String name();

    RiskScore assess(CreditRequest request);
}
