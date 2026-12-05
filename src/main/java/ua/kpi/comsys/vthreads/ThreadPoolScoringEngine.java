package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Підхід 1: класична модель. Фіксований ThreadPoolExecutor з обмеженою кількістю потоків ОС.
 */
public class ThreadPoolScoringEngine extends ExecutorScoringEngine {

    public ThreadPoolScoringEngine(List<ScoringBureau> bureaus, int poolSize) {
        super(bureaus, newPool(poolSize));
    }

    private static ExecutorService newPool(int poolSize) {
        if (poolSize <= 0) {
            throw new IllegalArgumentException("poolSize must be greater than 0");
        }
        return new ThreadPoolExecutor(
                poolSize, poolSize,
                0L, TimeUnit.MILLISECONDS,
                new LinkedBlockingQueue<>(),
                Thread.ofPlatform().name("scoring-pool-", 0).factory());
    }
}
