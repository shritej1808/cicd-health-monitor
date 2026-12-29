package com.shritej.cihealth.source;

import com.shritej.cihealth.domain.WorkflowRun;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Deterministic synthetic history so the dashboard is meaningful without a token: per repo a "CI" workflow
 * (~85% green, some flaky re-runs) and a "Deploy" workflow; the first repo's CI is currently red for 5 hours.
 */
@Component
@ConditionalOnProperty(name = "monitor.source", havingValue = "demo", matchIfMissing = true)
public class DemoRunSource implements RunSource {
    public List<WorkflowRun> fetch(String repo, Instant since) {
        Random rnd = new Random(repo.hashCode());
        Instant now = Instant.now().truncatedTo(ChronoUnit.MINUTES);
        List<WorkflowRun> out = new ArrayList<>();
        long id = Math.abs((long) repo.hashCode()) * 10_000L;
        boolean firstRepo = repo.endsWith("cloud-cost-guardrail");
        for (Instant t = since.plus(3, ChronoUnit.HOURS); t.isBefore(now); t = t.plus(5 + rnd.nextInt(10), ChronoUnit.HOURS)) {
            String sha = Long.toHexString(rnd.nextLong()).substring(0, 7);
            if (firstRepo && t.isAfter(now.minus(6, ChronoUnit.HOURS))) break;   // the deterministic red streak below owns the last 6h
            double roll = rnd.nextDouble();
            String conclusion = roll < 0.12 ? "failure" : roll < 0.15 ? "cancelled" : "success";
            int attempt = roll >= 0.15 && roll < 0.22 ? 2 : 1;   // passed on re-run → flaky
            Duration d = Duration.ofSeconds(180 + rnd.nextInt(300));
            Instant start = t.plusSeconds(5 + rnd.nextInt(40));
            out.add(new WorkflowRun(++id, repo, "CI", "main", sha, "push", "completed", conclusion, attempt, t, start, start.plus(d),
                    "https://github.com/" + repo + "/actions", true));
            if (rnd.nextDouble() < 0.3) {
                Instant ft = t.plus(20, ChronoUnit.MINUTES);
                out.add(new WorkflowRun(++id, repo, "CI", "feature/x", sha + "f", "pull_request", "completed",
                        rnd.nextDouble() < 0.3 ? "failure" : "success", 1, ft, ft.plusSeconds(20), ft.plusSeconds(260), null, false));
            }
            if ("success".equals(conclusion) && rnd.nextDouble() < 0.4) {
                Instant dt = start.plus(d).plusSeconds(30);
                out.add(new WorkflowRun(++id, repo, "Deploy", "main", sha, "workflow_run", "completed",
                        rnd.nextDouble() < 0.05 ? "failure" : "success", 1, dt, dt.plusSeconds(10), dt.plusSeconds(90 + rnd.nextInt(60)), null, true));
            }
        }
        if (firstRepo) {
            for (int h : new int[]{5, 2}) {
                Instant t = now.minus(h, ChronoUnit.HOURS);
                out.add(new WorkflowRun(++id, repo, "CI", "main", "red" + h, "push", "completed", "failure", 1, t, t.plusSeconds(15),
                        t.plusSeconds(200), "https://github.com/" + repo + "/actions", true));
            }
        }
        return out;
    }
}
