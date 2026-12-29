package com.shritej.cihealth.metrics;

import com.shritej.cihealth.domain.WorkflowRun;
import com.shritej.cihealth.metrics.WorkflowHealth.DayStat;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Pure functions over runs (no Spring). Definitions:
 * <ul>
 *   <li>Rates count only success / failure / timed_out (cancelled, skipped and in-progress runs are ignored).</li>
 *   <li>Flaky commit: same workflow + head SHA had at least one failing run AND at least one success, or a success on run_attempt > 1
 *       (GitHub re-runs overwrite the failed attempt in place).</li>
 *   <li>MTTR and red state use the default branch only (feature branches are expected to break).</li>
 *   <li>Score = 60·successRate + 20·(1 − min(1, 5·flakyShare)) + 20·(currently green ? 1 : 0). Grade A ≥ 90, B ≥ 75, C ≥ 60, D ≥ 40, F.</li>
 * </ul>
 */
public final class MetricsCalculator {
    private MetricsCalculator() {}

    public static List<WorkflowHealth> compute(List<WorkflowRun> runs, Instant now, int trendDays) {
        Map<String, List<WorkflowRun>> groups = runs.stream().collect(Collectors.groupingBy(r -> r.getRepo() + "\u0000" + r.getWorkflow(),
                TreeMap::new, Collectors.toList()));
        List<WorkflowHealth> out = new ArrayList<>();
        for (List<WorkflowRun> g : groups.values()) out.add(one(g, now, trendDays));
        out.sort(Comparator.comparingInt(WorkflowHealth::score));
        return out;
    }

    static WorkflowHealth one(List<WorkflowRun> all, Instant now, int trendDays) {
        List<WorkflowRun> runs = all.stream().sorted(Comparator.comparing(WorkflowRun::getCreatedAt)).toList();
        List<WorkflowRun> decided = runs.stream().filter(r -> r.succeeded() || r.failed()).toList();
        int failures = (int) decided.stream().filter(WorkflowRun::failed).count();
        double rate = decided.isEmpty() ? 1 : (decided.size() - failures) / (double) decided.size();

        List<Long> durations = runs.stream().map(WorkflowRun::duration).filter(Objects::nonNull).map(Duration::toSeconds).sorted().toList();
        OptionalDouble q = runs.stream().map(WorkflowRun::queueTime).filter(Objects::nonNull).mapToLong(Duration::toSeconds).average();

        Map<String, List<WorkflowRun>> bySha = decided.stream().filter(r -> r.getHeadSha() != null)
                .collect(Collectors.groupingBy(WorkflowRun::getHeadSha));
        int flaky = (int) bySha.values().stream().filter(l -> (l.stream().anyMatch(WorkflowRun::failed) && l.stream().anyMatch(WorkflowRun::succeeded))
                || l.stream().anyMatch(r -> r.succeeded() && r.getRunAttempt() > 1)).count();
        double flakyShare = bySha.isEmpty() ? 0 : flaky / (double) bySha.size();

        List<WorkflowRun> main = decided.stream().filter(WorkflowRun::isDefaultBranch).toList();
        List<Double> repairs = new ArrayList<>();
        Instant streakStart = null;
        for (WorkflowRun r : main) {
            if (r.failed() && streakStart == null) streakStart = r.getCreatedAt();
            else if (r.succeeded() && streakStart != null) {
                repairs.add(Duration.between(streakStart, r.getUpdatedAt() != null ? r.getUpdatedAt() : r.getCreatedAt()).toSeconds() / 60.0);
                streakStart = null;
            }
        }
        String last = main.isEmpty() ? (decided.isEmpty() ? null : decided.get(decided.size() - 1).getConclusion()) : main.get(main.size() - 1).getConclusion();
        boolean green = streakStart == null;
        String lastFailureUrl = decided.stream().filter(WorkflowRun::failed).reduce((a, b) -> b).map(WorkflowRun::getUrl).orElse(null);

        int score = (int) Math.round(60 * rate + 20 * (1 - Math.min(1, 5 * flakyShare)) + (green ? 20 : 0));
        String grade = score >= 90 ? "A" : score >= 75 ? "B" : score >= 60 ? "C" : score >= 40 ? "D" : "F";

        LocalDate today = now.atZone(ZoneOffset.UTC).toLocalDate();
        Map<LocalDate, int[]> days = new TreeMap<>();
        for (int i = trendDays - 1; i >= 0; i--) days.put(today.minusDays(i), new int[2]);
        for (WorkflowRun r : decided) {
            int[] d = days.get(r.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate());
            if (d != null) d[r.succeeded() ? 0 : 1]++;
        }
        List<DayStat> trend = days.entrySet().stream().map(e -> new DayStat(e.getKey().toString(), e.getValue()[0], e.getValue()[1])).toList();

        WorkflowRun first = runs.get(0);
        return new WorkflowHealth(first.getRepo(), first.getWorkflow(), decided.size(), failures, Math.round(rate * 1000) / 1000.0,
                percentile(durations, 50), percentile(durations, 95), q.isPresent() ? Math.round(q.getAsDouble()) : null,
                repairs.isEmpty() ? null : Math.round(repairs.stream().mapToDouble(d -> d).average().orElse(0) * 10) / 10.0,
                flaky, last, streakStart, lastFailureUrl, score, grade, trend);
    }

    /** Nearest-rank percentile on a sorted list. */
    static Long percentile(List<Long> sorted, int p) {
        if (sorted.isEmpty()) return null;
        int rank = (int) Math.ceil(p / 100.0 * sorted.size());
        return sorted.get(Math.max(0, Math.min(sorted.size() - 1, rank - 1)));
    }
}
