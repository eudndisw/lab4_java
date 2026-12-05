package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.*;

import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class PerformanceBenchmarkMainTest {

    @Test
    void percentilesOfOneToHundredMilliseconds() {
        long[] nanos = LongStream.rangeClosed(1, 100).map(ms -> ms * 1_000_000).toArray();
        assertEquals(50.0, PerformanceBenchmarkMain.percentileMs(nanos, 50), 1e-9);
        assertEquals(95.0, PerformanceBenchmarkMain.percentileMs(nanos, 95), 1e-9);
        assertEquals(99.0, PerformanceBenchmarkMain.percentileMs(nanos, 99), 1e-9);
        assertEquals(100.0, PerformanceBenchmarkMain.percentileMs(nanos, 100), 1e-9);
    }

    @Test
    void percentileOfSingleElementIsThatElement() {
        assertEquals(7.0, PerformanceBenchmarkMain.percentileMs(new long[] {7_000_000}, 99), 1e-9);
    }

    @Test
    void percentileOfEmptyArrayIsNaN() {
        assertTrue(Double.isNaN(PerformanceBenchmarkMain.percentileMs(new long[0], 50)));
    }

    @Test
    void parseArgsUsesDefaults() {
        PerformanceBenchmarkMain.Config config = PerformanceBenchmarkMain.parseArgs(new String[0]);
        assertEquals(10_000, config.requests());
        assertEquals(1_000, config.warmup());
        assertEquals(200, config.poolSize());
        assertEquals(1, config.delayDivisor());
    }

    @Test
    void parseArgsReadsOptions() {
        PerformanceBenchmarkMain.Config config = PerformanceBenchmarkMain.parseArgs(
                new String[] {"--requests", "500", "--warmup", "50", "--pool", "10", "--fast"});
        assertEquals(500, config.requests());
        assertEquals(50, config.warmup());
        assertEquals(10, config.poolSize());
        assertEquals(10, config.delayDivisor());
    }

    @Test
    void parseArgsRejectsBadInput() {
        assertThrows(IllegalArgumentException.class, () -> PerformanceBenchmarkMain.parseArgs(new String[] {"--bogus"}));
        assertThrows(IllegalArgumentException.class, () -> PerformanceBenchmarkMain.parseArgs(new String[] {"--requests"}));
        assertThrows(IllegalArgumentException.class, () -> PerformanceBenchmarkMain.parseArgs(new String[] {"--requests", "0"}));
    }

    @Test
    void randomRequestsAreAlwaysValid() {
        ThreadPoolScoringEngine engine = new ThreadPoolScoringEngine(SimulatedBureau.defaultBureaus(100), 3);
        try (engine) {
            for (int i = 0; i < 200; i++) {
                assertDoesNotThrow(() -> engine.evaluateRequest(PerformanceBenchmarkMain.randomRequest()));
            }
        }
    }
}
