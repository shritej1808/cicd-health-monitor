package com.shritej.cihealth.metrics;

import java.time.Instant;
import java.util.List;

/**
 * Health of one workflow in one repo over the analysis window.
 * Durations are in seconds. {@code mttrMinutes}: mean time from the first failure of a red streak on the default branch
 * to the run that turned it green again. {@code redSince}: start of the current red streak (null when green).
 */
public record WorkflowHealth(String repo, String workflow, int runs, int failures, double successRate,
                             Long p50Seconds, Long p95Seconds, Long avgQueueSeconds, Double mttrMinutes,
                             int flakyCommits, String lastConclusion, Instant redSince, String lastFailureUrl,
                             int score, String grade, List<DayStat> trend) {
    public record DayStat(String day, int success, int failure) {}
}
