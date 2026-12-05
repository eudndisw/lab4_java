package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

class SimulatedBureauTest {

    private static final CreditRequest REQUEST = new CreditRequest("1234567890", new BigDecimal("5000.00"), 12);

    @Test
    void constructorValidatesArguments() {
        assertThrows(IllegalArgumentException.class, () -> new SimulatedBureau(null, 1, 2, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedBureau(" ", 1, 2, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedBureau("A", -1, 2, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedBureau("A", 5, 4, 0));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedBureau("A", 1, 2, -0.1));
        assertThrows(IllegalArgumentException.class, () -> new SimulatedBureau("A", 1, 2, 1.1));
    }

    @Test
    void scoreIsWithinAllowedRangeAndCarriesBureauName() {
        SimulatedBureau bureau = new SimulatedBureau("Bureau X", 0, 1, 0);
        for (int i = 0; i < 200; i++) {
            RiskScore score = bureau.assess(REQUEST);
            assertEquals("Bureau X", score.agencyName());
            assertTrue(score.score() >= 300 && score.score() <= 850, "score = " + score.score());
        }
    }

    @Test
    void assessBlocksForAtLeastMinimumDelay() {
        SimulatedBureau bureau = new SimulatedBureau("A", 50, 60, 0);
        long start = System.nanoTime();
        bureau.assess(REQUEST);
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;
        assertTrue(elapsedMs >= 49, "elapsed = " + elapsedMs);
    }

    @Test
    void blacklistProbabilityBoundaries() {
        assertTrue(new SimulatedBureau("A", 0, 0, 1.0).assess(REQUEST).isBlacklisted());
        assertFalse(new SimulatedBureau("A", 0, 0, 0.0).assess(REQUEST).isBlacklisted());
    }

    @Test
    void interruptedThreadCausesIllegalStateExceptionAndKeepsInterruptFlag() {
        SimulatedBureau bureau = new SimulatedBureau("A", 1000, 1000, 0);
        Thread.currentThread().interrupt();
        try {
            assertThrows(IllegalStateException.class, () -> bureau.assess(REQUEST));
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted(); // скинути прапорець, щоб не вплинути на інші тести
        }
    }

    @Test
    void defaultBureausMatchSpecification() {
        List<ScoringBureau> bureaus = SimulatedBureau.defaultBureaus(1);
        assertEquals(List.of("Bureau CreditHistory", "BankInternalScoring", "BlacklistRegistry"),
                bureaus.stream().map(ScoringBureau::name).toList());
        assertThrows(IllegalArgumentException.class, () -> SimulatedBureau.defaultBureaus(0));
    }
}
