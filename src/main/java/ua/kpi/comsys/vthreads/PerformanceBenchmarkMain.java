package ua.kpi.comsys.vthreads;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

/**
 * Навантажувальний бенчмарк трьох реалізацій FinancialScoringEngine.
 *
 * Для кожного підходу: фаза розігріву (за замовчуванням 1 000 запитів), потім замір
 * 10 000 одночасних запитів. Вимірюється загальний час, throughput, p50/p95/p99,
 * пікова кількість платформних потоків та використання Heap.
 *
 */
public final class PerformanceBenchmarkMain {

    private static final int DEFAULT_REQUESTS = 10_000;
    private static final int DEFAULT_WARMUP = 1_000;
    private static final int DEFAULT_POOL_SIZE = 200;

    record Config(int requests, int warmup, int poolSize, int delayDivisor) {}

    record Result(String name, int requests, int failures, long totalMs, double throughput,
                  double p50, double p95, double p99, int peakThreads, long heapBeforeMb, long heapAfterMb) {}

    private PerformanceBenchmarkMain() {
    }

    public static void main(String[] args) {
        Config config = parseArgs(args);
        printHeader(config);

        List<Result> results = new ArrayList<>();
        results.add(benchmark("ThreadPoolExecutor", config,
                () -> new ThreadPoolScoringEngine(SimulatedBureau.defaultBureaus(config.delayDivisor()), config.poolSize())));
        results.add(benchmark("CompletableFuture", config,
                () -> new CompletableFutureScoringEngine(SimulatedBureau.defaultBureaus(config.delayDivisor()), config.poolSize())));
        results.add(benchmark("Virtual Threads", config,
                () -> new VirtualThreadScoringEngine(SimulatedBureau.defaultBureaus(config.delayDivisor()))));

        printComparison(results);
    }

    // benchmark

    private static Result benchmark(String name, Config config, Supplier<AbstractScoringEngine> factory) {
        System.out.printf("%n--- %s ---%n", name);
        ThreadMXBean threads = ManagementFactory.getThreadMXBean();

        try (AbstractScoringEngine engine = factory.get()) {
            System.out.printf("Warm-up phase: %d requests...%n", config.warmup());
            runLoad(engine, config.warmup(), new long[config.warmup()]);

            System.gc();
            long heapBefore = usedHeapMb();
            threads.resetPeakThreadCount();

            System.out.printf("Execution phase: %d requests...%n", config.requests());
            long[] latencies = new long[config.requests()];
            long start = System.nanoTime();
            int failures = runLoad(engine, config.requests(), latencies);
            long totalNanos = System.nanoTime() - start;

            int peakThreads = threads.getPeakThreadCount();
            long heapAfter = usedHeapMb();

            long[] successful = Arrays.stream(latencies).filter(l -> l >= 0).sorted().toArray();
            long totalMs = totalNanos / 1_000_000;
            double throughput = config.requests() / (totalNanos / 1_000_000_000.0);
            Result result = new Result(name, config.requests(), failures, totalMs, throughput,
                    percentileMs(successful, 50), percentileMs(successful, 95), percentileMs(successful, 99),
                    peakThreads, heapBefore, heapAfter);
            printResult(result);
            return result;
        }
    }

    /**
     * Надсилає n одночасних запитів. Генератор навантаження працює на віртуальних потоках
     * для всіх підходів однаково, тому порівнюється саме модель виконання всередині сервісу.
     * Повертає кількість невдалих запитів; у latencies записується час кожного успішного запиту (нс).
     */
    static int runLoad(AbstractScoringEngine engine, int n, long[] latencies) {
        AtomicInteger failures = new AtomicInteger();
        try (ExecutorService driver = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < n; i++) {
                final int index = i;
                driver.submit(() -> {
                    CreditRequest request = randomRequest();
                    long start = System.nanoTime();
                    try {
                        engine.evaluateRequest(request);
                        latencies[index] = System.nanoTime() - start;
                    } catch (RuntimeException e) {
                        latencies[index] = -1;
                        failures.incrementAndGet();
                    }
                });
            }
        }
        return failures.get();
    }

    static CreditRequest randomRequest() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder taxId = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            taxId.append(random.nextInt(10));
        }
        BigDecimal amount = BigDecimal.valueOf(random.nextLong(100_000, 100_000_001), 2);
        return new CreditRequest(taxId.toString(), amount, random.nextInt(1, 121));
    }

    // metrics

    /**
     * Heap Usage у мегабайтах за формулою зі специфікації.
     */
    static long usedHeapMb() {
        Runtime runtime = Runtime.getRuntime();
        return (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
    }

    /**
     * Перцентиль (метод найближчого рангу) у мілісекундах. Масив має бути відсортований (нс).
     */
    public static double percentileMs(long[] sortedNanos, double percentile) {
        if (sortedNanos.length == 0) {
            return Double.NaN;
        }
        int rank = (int) Math.ceil(percentile / 100.0 * sortedNanos.length);
        int index = Math.min(Math.max(rank - 1, 0), sortedNanos.length - 1);
        return sortedNanos[index] / 1_000_000.0;
    }

    // output

    private static void printHeader(Config config) {
        System.out.println("=== Performance Benchmark: FinancialScoringEngine ===");
        System.out.printf("Java: %s, available processors: %d%n", System.getProperty("java.version"),
                Runtime.getRuntime().availableProcessors());
        System.out.printf("Requests: %d (warm-up: %d), platform thread pool size: %d, bureau latency: %d-%d ms%n",
                config.requests(), config.warmup(), config.poolSize(),
                300 / config.delayDivisor(), 700 / config.delayDivisor());
    }

    private static void printResult(Result r) {
        System.out.printf(Locale.ROOT, "Total time:            %d ms%n", r.totalMs());
        System.out.printf(Locale.ROOT, "Throughput:           %.1f ops/sec%n", r.throughput());
        System.out.printf(Locale.ROOT, "Latency p50/p95/p99:  %.1f / %.1f / %.1f ms%n", r.p50(), r.p95(), r.p99());
        System.out.printf(Locale.ROOT, "Peak platform threads: %d%n", r.peakThreads());
        System.out.printf(Locale.ROOT, "Heap (before / after): %d / %d MB%n", r.heapBeforeMb(), r.heapAfterMb());
        System.out.printf(Locale.ROOT, "Failed requests:        %d%n", r.failures());
    }

    private static void printComparison(List<Result> results) {
        System.out.println();
        System.out.println("=== COMPARISON REPORT ===");
        System.out.printf(Locale.ROOT, "%-20s %10s %12s %9s %9s %9s %8s %10s%n",
                "Approach", "Time, ms", "ops/sec", "p50, ms", "p95, ms", "p99, ms", "Threads", "Heap, MB");
        for (Result r : results) {
            System.out.printf(Locale.ROOT, "%-20s %10d %12.1f %9.1f %9.1f %9.1f %8d %10d%n",
                    r.name(), r.totalMs(), r.throughput(), r.p50(), r.p95(), r.p99(), r.peakThreads(), r.heapAfterMb());
        }

        Result fastest = results.stream().max((a, b) -> Double.compare(a.throughput(), b.throughput())).orElseThrow();
        Result threadPool = results.get(0);
        Result virtual = results.get(2);
        System.out.println();
        System.out.printf(Locale.ROOT, "Highest throughput: %s (%.1f ops/sec)%n", fastest.name(), fastest.throughput());
        System.out.printf(Locale.ROOT, "Virtual Threads throughput is %.1fx that of ThreadPoolExecutor%n",
                virtual.throughput() / threadPool.throughput());
        System.out.printf(Locale.ROOT, "Peak platform threads: ThreadPoolExecutor = %d, Virtual Threads = %d%n",
                threadPool.peakThreads(), virtual.peakThreads());
    }

    // arguments

    static Config parseArgs(String[] args) {
        int requests = DEFAULT_REQUESTS;
        int warmup = DEFAULT_WARMUP;
        int pool = DEFAULT_POOL_SIZE;
        int divisor = 1;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--requests" -> requests = positive(args, ++i, "--requests");
                case "--warmup" -> warmup = positive(args, ++i, "--warmup");
                case "--pool" -> pool = positive(args, ++i, "--pool");
                case "--fast" -> divisor = 10;
                default -> throw new IllegalArgumentException("Unknown argument: " + args[i]);
            }
        }
        return new Config(requests, warmup, pool, divisor);
    }

    private static int positive(String[] args, int index, String name) {
        if (index >= args.length) {
            throw new IllegalArgumentException("Missing value for " + name);
        }
        int value = Integer.parseInt(args[index]);
        if (value <= 0) {
            throw new IllegalArgumentException(name + " must be greater than 0");
        }
        return value;
    }
}
