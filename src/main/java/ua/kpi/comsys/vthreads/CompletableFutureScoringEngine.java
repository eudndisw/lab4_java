package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Підхід 2: асинхронний ланцюжок на CompletableFuture (supplyAsync + allOf + thenApply).
 * Завдання виконуються на пулі платформних потоків. Оскільки бюро блокують потік
 * через Thread.sleep(), обмеженість пулу так само впливає на пропускну здатність.
 */
public class CompletableFutureScoringEngine extends AbstractScoringEngine {

    private final ExecutorService executor;

    public CompletableFutureScoringEngine(List<ScoringBureau> bureaus, int poolSize) {
        super(bureaus);
        if (poolSize <= 0) {
            throw new IllegalArgumentException("poolSize must be greater than 0");
        }
        this.executor = Executors.newFixedThreadPool(poolSize, Thread.ofPlatform().name("cf-pool-", 0).factory());
    }

    /**
     * Неблокуюча версія: повертає майбутній результат одразу, не чекаючи бюро.
     */
    public CompletableFuture<ScoringVerdict> evaluateRequestAsync(CreditRequest request) {
        CreditRequestValidator.validate(request);
        long startNanos = System.nanoTime();
        return queryBureausAsync(request).thenApply(scores -> buildVerdict(request, scores, startNanos));
    }

    @Override
    protected List<RiskScore> collectScores(CreditRequest request) {
        try {
            return queryBureausAsync(request).join();
        } catch (CompletionException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            throw new IllegalStateException("Scoring bureau failed: " + cause.getMessage(), cause);
        }
    }

    private CompletableFuture<List<RiskScore>> queryBureausAsync(CreditRequest request) {
        List<CompletableFuture<RiskScore>> futures = bureaus.stream()
                .map(bureau -> CompletableFuture.supplyAsync(() -> bureau.assess(request), executor))
                .toList();
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture<?>[0]))
                .thenApply(ignored -> futures.stream().map(CompletableFuture::join).toList());
    }

    @Override
    public void close() {
        executor.close();
    }
}
