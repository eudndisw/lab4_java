package ua.kpi.comsys.vthreads;

import java.util.List;
import java.util.concurrent.Executors;

/**
 * Підхід 3: кожне блокуюче I/O-завдання виконується у власному віртуальному потоці.
 * Потоків ОС потрібно мало (лише carrier-потоки), тому кількість одночасних запитів
 * обмежена пам'яттю, а не кількістю потоків операційної системи.
 */
public class VirtualThreadScoringEngine extends ExecutorScoringEngine {

    public VirtualThreadScoringEngine(List<ScoringBureau> bureaus) {
        super(bureaus, Executors.newVirtualThreadPerTaskExecutor());
    }
}
