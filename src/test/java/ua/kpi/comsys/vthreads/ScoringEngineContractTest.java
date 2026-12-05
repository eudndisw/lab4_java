package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * Спільні тести для всіх трьох реалізацій: кожна повинна вести себе однаково.
 * Конкретні підкласи лише створюють потрібний рушій.
 */
@Timeout(20)
abstract class ScoringEngineContractTest {

    private static final Pattern TRACE_PATTERN = Pattern.compile(
            "TRACE-FIN-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");

    private AbstractScoringEngine engine;

    abstract AbstractScoringEngine createEngine(List<ScoringBureau> bureaus);

    record StubBureau(String name, int score, boolean isBlacklisted) implements ScoringBureau {
        @Override
        public RiskScore assess(CreditRequest request) {
            return new RiskScore(name, score, isBlacklisted);
        }
    }

    record FailingBureau(String name) implements ScoringBureau {
        @Override
        public RiskScore assess(CreditRequest request) {
            throw new RuntimeException("Bureau timeout");
        }
    }

    @AfterEach
    void tearDown() {
        if (engine != null) {
            engine.close();
        }
    }

    private AbstractScoringEngine engineWithScores(int s1, int s2, int s3, boolean blacklistedInThird) {
        engine = createEngine(List.of(
                new StubBureau("Bureau CreditHistory", s1, false),
                new StubBureau("BankInternalScoring", s2, false),
                new StubBureau("BlacklistRegistry", s3, blacklistedInThird)));
        return engine;
    }

    private static CreditRequest validRequest() {
        return new CreditRequest("1234567890", new BigDecimal("50000.00"), 24);
    }

    // ---------------------------------------------------------------- validation

    @Test
    void throwsOnNullRequest() {
        assertThrows(IllegalArgumentException.class, () -> engineWithScores(700, 700, 700, false).evaluateRequest(null));
    }

    @Test
    void throwsOnInvalidTaxId() {
        AbstractScoringEngine e = engineWithScores(700, 700, 700, false);
        for (String taxId : new String[] {null, "", "123456789", "12345678901", "abcdefghij", "12345 7890", "١٢٣٤٥٦٧٨٩٠"}) {
            assertThrows(IllegalArgumentException.class,
                    () -> e.evaluateRequest(new CreditRequest(taxId, new BigDecimal("5000.00"), 12)),
                    "taxId = " + taxId);
        }
    }

    @Test
    void throwsOnInvalidAmount() {
        AbstractScoringEngine e = engineWithScores(700, 700, 700, false);
        for (BigDecimal amount : new BigDecimal[] {
                null, BigDecimal.ZERO, new BigDecimal("-5000.00"), new BigDecimal("999.99"), new BigDecimal("1000000.01")}) {
            assertThrows(IllegalArgumentException.class,
                    () -> e.evaluateRequest(new CreditRequest("1234567890", amount, 12)),
                    "amount = " + amount);
        }
    }

    @Test
    void throwsOnInvalidTerm() {
        AbstractScoringEngine e = engineWithScores(700, 700, 700, false);
        for (int term : new int[] {Integer.MIN_VALUE, -1, 0, 121, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                    () -> e.evaluateRequest(new CreditRequest("1234567890", new BigDecimal("5000.00"), term)),
                    "term = " + term);
        }
    }

    @Test
    void acceptsBoundaryValues() {
        AbstractScoringEngine e = engineWithScores(700, 700, 700, false);
        assertDoesNotThrow(() -> e.evaluateRequest(new CreditRequest("0000000000", new BigDecimal("1000.00"), 1)));
        assertDoesNotThrow(() -> e.evaluateRequest(new CreditRequest("9999999999", new BigDecimal("1000000.00"), 120)));
    }

    @Test
    void constructorRejectsInvalidBureaus() {
        assertThrows(IllegalArgumentException.class, () -> createEngine(null));
        assertThrows(IllegalArgumentException.class, () -> createEngine(List.of()));
    }

    // ---------------------------------------------------------------- scoring rules

    @Test
    void finalScoreIsArithmeticMeanOfThreeScores() {
        ScoringVerdict verdict = engineWithScores(600, 700, 800, false).evaluateRequest(validRequest());
        assertEquals(700, verdict.finalScore());
    }

    @Test
    void finalScoreUsesIntegerDivision() {
        // (650 + 650 + 651) / 3 = 650 (1951 / 3 = 650,33...)
        assertEquals(650, engineWithScores(650, 650, 651, false).evaluateRequest(validRequest()).finalScore());
    }

    @Test
    void approvedWhenFinalScoreIsAtLeast650() {
        assertTrue(engineWithScores(650, 650, 650, false).evaluateRequest(validRequest()).approved());
        assertTrue(engineWithScores(850, 850, 850, false).evaluateRequest(validRequest()).approved());
    }

    @Test
    void rejectedWhenFinalScoreIsBelow650() {
        ScoringVerdict verdict = engineWithScores(649, 649, 649, false).evaluateRequest(validRequest());
        assertFalse(verdict.approved());
        assertEquals(649, verdict.finalScore());
    }

    @Test
    void blacklistedRequestIsRejectedWithZeroScoreEvenWithHighScores() {
        ScoringVerdict verdict = engineWithScores(850, 850, 850, true).evaluateRequest(validRequest());
        assertFalse(verdict.approved());
        assertEquals(0, verdict.finalScore());
    }

    @Test
    void anyBureauCanBlacklist() {
        engine = createEngine(List.of(
                new StubBureau("A", 800, true),
                new StubBureau("B", 800, false),
                new StubBureau("C", 800, false)));
        ScoringVerdict verdict = engine.evaluateRequest(validRequest());
        assertFalse(verdict.approved());
        assertEquals(0, verdict.finalScore());
    }

    // ---------------------------------------------------------------- verdict content

    @Test
    void verdictContainsOriginalRequestAndTraceId() {
        CreditRequest request = validRequest();
        ScoringVerdict verdict = engineWithScores(700, 700, 700, false).evaluateRequest(request);
        assertSame(request, verdict.request());
        assertTrue(TRACE_PATTERN.matcher(verdict.traceId()).matches(), verdict.traceId());
        assertTrue(verdict.processingTimeMs() >= 0);
    }

    @Test
    void traceIdsAreUnique() {
        AbstractScoringEngine e = engineWithScores(700, 700, 700, false);
        assertNotEquals(e.evaluateRequest(validRequest()).traceId(), e.evaluateRequest(validRequest()).traceId());
    }

    @Test
    void bureausAreQueriedInParallel() {
        // кожне бюро спить 300 мс; послідовне опитування зайняло б щонайменше 900 мс
        engine = createEngine(List.of(
                new SimulatedBureau("A", 300, 300, 0),
                new SimulatedBureau("B", 300, 300, 0),
                new SimulatedBureau("C", 300, 300, 0)));
        ScoringVerdict verdict = engine.evaluateRequest(validRequest());
        assertTrue(verdict.processingTimeMs() >= 300, "took " + verdict.processingTimeMs());
        assertTrue(verdict.processingTimeMs() < 800, "took " + verdict.processingTimeMs());
    }

    // ---------------------------------------------------------------- failures

    @Test
    void bureauFailureIsReportedAsIllegalStateException() {
        engine = createEngine(List.of(
                new StubBureau("A", 700, false),
                new FailingBureau("B"),
                new StubBureau("C", 700, false)));
        IllegalStateException e = assertThrows(IllegalStateException.class, () -> engine.evaluateRequest(validRequest()));
        assertTrue(e.getMessage().contains("Bureau timeout"), e.getMessage());
    }

    // ---------------------------------------------------------------- concurrency

    @Test
    void handlesManyConcurrentRequests() throws Exception {
        engine = createEngine(List.of(
                new SimulatedBureau("A", 20, 40, 0),
                new SimulatedBureau("B", 20, 40, 0),
                new SimulatedBureau("C", 20, 40, 0)));
        AbstractScoringEngine e = engine;
        try (ExecutorService callers = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ScoringVerdict>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < 100; i++) {
                futures.add(callers.submit(() -> e.evaluateRequest(validRequest())));
            }
            for (Future<ScoringVerdict> future : futures) {
                ScoringVerdict verdict = future.get();
                assertTrue(verdict.finalScore() >= 0 && verdict.finalScore() <= 850);
            }
        }
    }
}
