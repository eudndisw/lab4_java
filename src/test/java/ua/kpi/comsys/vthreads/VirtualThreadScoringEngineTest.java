package ua.kpi.comsys.vthreads;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class VirtualThreadScoringEngineTest extends ScoringEngineContractTest {

    @Override
    AbstractScoringEngine createEngine(List<ScoringBureau> bureaus) {
        return new VirtualThreadScoringEngine(bureaus);
    }

    @Test
    @Timeout(30)
    void tenThousandBlockingRequestsFinishQuickly() throws Exception {
        // 10 000 запитів x 3 бюро по 100 мс: на пулі з 10 потоків це зайняло б ~300 с
        List<ScoringBureau> bureaus = List.of(
                new SimulatedBureau("A", 100, 100, 0),
                new SimulatedBureau("B", 100, 100, 0),
                new SimulatedBureau("C", 100, 100, 0));
        try (VirtualThreadScoringEngine engine = new VirtualThreadScoringEngine(bureaus);
             ExecutorService callers = Executors.newVirtualThreadPerTaskExecutor()) {
            List<Future<ScoringVerdict>> futures = new ArrayList<>();
            for (int i = 0; i < 10_000; i++) {
                futures.add(callers.submit(
                        () -> engine.evaluateRequest(new CreditRequest("1234567890", new BigDecimal("5000.00"), 12))));
            }
            for (Future<ScoringVerdict> future : futures) {
                assertNotNull(future.get());
            }
        }
    }
}
