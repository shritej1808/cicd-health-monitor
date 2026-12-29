package com.shritej.cihealth;

import static org.assertj.core.api.Assertions.assertThat;

import com.shritej.cihealth.domain.WorkflowRun;
import com.shritej.cihealth.metrics.MetricsCalculator;
import com.shritej.cihealth.metrics.WorkflowHealth;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class MetricsCalculatorTest {
    private static final Instant T0 = Instant.parse("2026-03-01T00:00:00Z");
    private static long id = 1;

    private static WorkflowRun run(int hour, String sha, String conclusion, int attempt, int durationSec, boolean main) {
        Instant c = T0.plusSeconds(hour * 3600L);
        return new WorkflowRun(id++, "o/r", "CI", main ? "main" : "dev", sha, "push", "completed", conclusion, attempt,
                c, c.plusSeconds(30), c.plusSeconds(30 + durationSec), "https://x/" + id, main);
    }

    @Test
    void computesRatesPercentilesMttrAndFlakiness() {
        List<WorkflowRun> runs = new ArrayList<>(List.of(
                run(0, "a", "success", 1, 100, true),
                run(1, "b", "failure", 1, 200, true),          // red streak starts at hour 1
                run(2, "b", "success", 1, 300, true),          // same sha passes → flaky; streak repaired
                run(3, "c", "success", 2, 400, true),          // passed on re-run → flaky
                run(4, "d", "cancelled", 1, 50, true),         // ignored in rates
                run(5, "e", "failure", 1, 500, false)));       // feature branch failure: counts in rate, not in MTTR/red
        WorkflowHealth h = MetricsCalculator.compute(runs, T0.plusSeconds(6 * 3600), 3).get(0);
        assertThat(h.runs()).isEqualTo(5);
        assertThat(h.failures()).isEqualTo(2);
        assertThat(h.successRate()).isEqualTo(0.6);
        assertThat(h.flakyCommits()).isEqualTo(2);
        assertThat(h.mttrMinutes()).isEqualTo(65.5);        // failure created 01:00 → fixing run finished 02:05:30
        assertThat(h.redSince()).isNull();
        assertThat(h.p50Seconds()).isEqualTo(200L);
        assertThat(h.p95Seconds()).isEqualTo(500L);
        assertThat(h.avgQueueSeconds()).isEqualTo(30L);
        assertThat(h.trend()).hasSize(3);
    }

    @Test
    void currentRedStreakAndScore() {
        List<WorkflowRun> runs = List.of(run(0, "a", "success", 1, 60, true), run(1, "b", "failure", 1, 60, true), run(2, "c", "timed_out", 1, 60, true));
        WorkflowHealth h = MetricsCalculator.compute(runs, T0.plusSeconds(5 * 3600), 1).get(0);
        assertThat(h.redSince()).isEqualTo(T0.plusSeconds(3600));
        assertThat(h.lastConclusion()).isEqualTo("timed_out");
        assertThat(h.score()).isEqualTo(40);                // 60·(1/3) + 20·1 + 0
        assertThat(h.grade()).isEqualTo("D");
    }
}
