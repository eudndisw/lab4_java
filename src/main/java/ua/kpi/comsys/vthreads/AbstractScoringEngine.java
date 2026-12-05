package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.UUID;

/**
 * Спільна частина всіх трьох реалізацій: валідація, підрахунок вердикту, traceId.
 * Підкласи визначають лише одне: як саме паралельно опитати бюро (collectScores).
 */
public abstract class AbstractScoringEngine implements FinancialScoringEngine, AutoCloseable {

    public static final String TRACE_PREFIX = "TRACE-FIN-";
    public static final int APPROVAL_THRESHOLD = 650;

    protected final List<ScoringBureau> bureaus;

    protected AbstractScoringEngine(List<ScoringBureau> bureaus) {
        if (bureaus == null || bureaus.isEmpty() || bureaus.stream().anyMatch(java.util.Objects::isNull)) {
            throw new IllegalArgumentException("bureaus must be a non-empty list without nulls");
        }
        this.bureaus = List.copyOf(bureaus);
    }

    @Override
    public final ScoringVerdict evaluateRequest(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long startNanos = System.nanoTime();
        List<RiskScore> scores = collectScores(request);
        return buildVerdict(request, scores, startNanos);
    }

    /**
     * Паралельно опитує всі бюро та повертає їхні відповіді.
     * Якщо будь-яке бюро завершилось помилкою, кидає IllegalStateException.
     */
    protected abstract List<RiskScore> collectScores(CreditRequest request);

    @Override
    public abstract void close();

    protected static ScoringVerdict buildVerdict(CreditRequest request, List<RiskScore> scores, long startNanos) {
        boolean blacklisted = scores.stream().anyMatch(RiskScore::isBlacklisted);
        int sum = 0;
        for (RiskScore score : scores) {
            sum += score.score();
        }
        int finalScore = blacklisted ? 0 : sum / scores.size();
        boolean approved = !blacklisted && finalScore >= APPROVAL_THRESHOLD;
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;
        return new ScoringVerdict(TRACE_PREFIX + UUID.randomUUID(), request, finalScore, approved, elapsedMs);
    }
}
