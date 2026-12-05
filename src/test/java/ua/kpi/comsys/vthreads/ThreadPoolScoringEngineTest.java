package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;

class ThreadPoolScoringEngineTest extends ScoringEngineContractTest {

    @Override
    AbstractScoringEngine createEngine(List<ScoringBureau> bureaus) {
        return new ThreadPoolScoringEngine(bureaus, 10);
    }

    @Test
    void rejectsNonPositivePoolSize() {
        List<ScoringBureau> bureaus = SimulatedBureau.defaultBureaus(10);
        assertThrows(IllegalArgumentException.class, () -> new ThreadPoolScoringEngine(bureaus, 0));
        assertThrows(IllegalArgumentException.class, () -> new ThreadPoolScoringEngine(bureaus, -3));
    }
}
