package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

class CompletableFutureScoringEngineTest extends ScoringEngineContractTest {

    @Override
    AbstractScoringEngine createEngine(List<ScoringBureau> bureaus) {
        return new CompletableFutureScoringEngine(bureaus, 10);
    }

    @Test
    void rejectsNonPositivePoolSize() {
        List<ScoringBureau> bureaus = SimulatedBureau.defaultBureaus(10);
        assertThrows(IllegalArgumentException.class, () -> new CompletableFutureScoringEngine(bureaus, 0));
    }

    @Test
    void asyncVersionCompletesWithVerdict() throws Exception {
        try (CompletableFutureScoringEngine engine = new CompletableFutureScoringEngine(List.of(
                new StubBureauHolder("A", 700), new StubBureauHolder("B", 700), new StubBureauHolder("C", 700)), 3)) {
            CompletableFuture<ScoringVerdict> future =
                    engine.evaluateRequestAsync(new CreditRequest("1234567890", new BigDecimal("2000.00"), 6));
            ScoringVerdict verdict = future.get();
            assertEquals(700, verdict.finalScore());
            assertTrue(verdict.approved());
        }
    }

    @Test
    void asyncVersionValidatesSynchronously() {
        try (CompletableFutureScoringEngine engine = new CompletableFutureScoringEngine(SimulatedBureau.defaultBureaus(10), 3)) {
            assertThrows(IllegalArgumentException.class, () -> engine.evaluateRequestAsync(null));
        }
    }

    private record StubBureauHolder(String name, int score) implements ScoringBureau {
        @Override
        public RiskScore assess(CreditRequest request) {
            return new RiskScore(name, score, false);
        }
    }
}
