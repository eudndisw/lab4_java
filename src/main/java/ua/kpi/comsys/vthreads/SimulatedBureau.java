package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Імітація бюро: блокуюча затримка (Thread.sleep) та випадковий кредитний рейтинг 300-850.
 */
public class SimulatedBureau implements ScoringBureau {

    public static final int MIN_SCORE = 300;
    public static final int MAX_SCORE = 850;

    private final String name;
    private final int minDelayMs;
    private final int maxDelayMs;
    private final double blacklistProbability;

    public SimulatedBureau(String name, int minDelayMs, int maxDelayMs, double blacklistProbability) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("name cannot be null or blank");
        }
        if (minDelayMs < 0 || maxDelayMs < minDelayMs) {
            throw new IllegalArgumentException("delay range is invalid");
        }
        if (blacklistProbability < 0.0 || blacklistProbability > 1.0) {
            throw new IllegalArgumentException("blacklistProbability must be in [0, 1]");
        }
        this.name = name;
        this.minDelayMs = minDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.blacklistProbability = blacklistProbability;
    }

    /**
     * Три бюро зі специфікації із затримкою 300-700 мс.
     * delayDivisor &gt; 1 пропорційно зменшує затримки (для швидких запусків).
     */
    public static List<ScoringBureau> defaultBureaus(int delayDivisor) {
        if (delayDivisor < 1) {
            throw new IllegalArgumentException("delayDivisor must be at least 1");
        }
        int min = 300 / delayDivisor;
        int max = 700 / delayDivisor;
        return List.of(
                new SimulatedBureau("Bureau CreditHistory", min, max, 0.0),
                new SimulatedBureau("BankInternalScoring", min, max, 0.0),
                new SimulatedBureau("BlacklistRegistry", min, max, 0.05));
    }

    @Override
    public String name() {
        return name;
    }

    @Override
    public RiskScore assess(CreditRequest request) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        try {
            Thread.sleep(random.nextInt(minDelayMs, maxDelayMs + 1));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(name + " was interrupted", e);
        }
        int score = random.nextInt(MIN_SCORE, MAX_SCORE + 1);
        boolean blacklisted = random.nextDouble() < blacklistProbability;
        return new RiskScore(name, score, blacklisted);
    }
}
