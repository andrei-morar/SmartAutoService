package com.smartautoservice.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.LongAdder;

@Component
public class AiUsageTracker {

    private final LongAdder diagnosisCount = new LongAdder();
    private final LongAdder totalLatencyMillis = new LongAdder();
    private final LongAdder totalTokens = new LongAdder();

    public void recordDiagnosis(OllamaClient.OllamaResult result) {
        diagnosisCount.increment();
        totalLatencyMillis.add(result.latencyMillis());
        totalTokens.add(result.totalTokens());
    }

    public void recordAuxiliaryGeneration(OllamaClient.OllamaResult result) {
        totalTokens.add(result.totalTokens());
    }

    public UsageSnapshot snapshot() {
        long count = diagnosisCount.sum();
        return new UsageSnapshot(
                count,
                count == 0 ? 0 : (double) totalLatencyMillis.sum() / count,
                totalTokens.sum());
    }

    public record UsageSnapshot(long diagnosisCount, double averageLatencyMillis, long totalTokensConsumed) {
    }
}
