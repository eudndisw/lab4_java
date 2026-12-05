package ua.kpi.comsys.vthreads;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;

/**
 * Базова реалізація "submit + Future.get()" поверх довільного ExecutorService.
 * Від типу виконавця залежить, що саме буде виконувати блокуючі виклики:
 * пул платформних потоків чи віртуальні потоки.
 */
public abstract class ExecutorScoringEngine extends AbstractScoringEngine {

    private final ExecutorService executor;

    protected ExecutorScoringEngine(List<ScoringBureau> bureaus, ExecutorService executor) {
        super(bureaus);
        this.executor = executor;
    }

    @Override
    protected List<RiskScore> collectScores(CreditRequest request) {
        List<Future<RiskScore>> futures = new ArrayList<>(bureaus.size());
        for (ScoringBureau bureau : bureaus) {
            Callable<RiskScore> task = () -> bureau.assess(request);
            futures.add(executor.submit(task));
        }
        List<RiskScore> scores = new ArrayList<>(futures.size());
        try {
            for (Future<RiskScore> future : futures) {
                scores.add(future.get());
            }
        } catch (InterruptedException e) {
            cancelAll(futures);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for scoring bureaus", e);
        } catch (ExecutionException e) {
            cancelAll(futures);
            throw new IllegalStateException("Scoring bureau failed: " + e.getCause().getMessage(), e.getCause());
        }
        return scores;
    }

    private static void cancelAll(List<Future<RiskScore>> futures) {
        for (Future<RiskScore> future : futures) {
            future.cancel(true);
        }
    }

    @Override
    public void close() {
        executor.close();
    }
}
