package com.shritej.cihealth.service;

import com.shritej.cihealth.MonitorProperties;
import com.shritej.cihealth.domain.*;
import com.shritej.cihealth.metrics.MetricsCalculator;
import com.shritej.cihealth.metrics.WorkflowHealth;
import com.shritej.cihealth.source.RunSource;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/** Sync (pull runs → upsert), compute health, and raise one alert per long red streak on a default branch. */
@Service
public class MonitorService {
    private static final Logger log = LoggerFactory.getLogger(MonitorService.class);

    public record SyncResult(int repos, int runs, List<String> errors, int alerts) {}
    public record Summary(int workflows, int runs, double successRate, Long medianDurationSeconds, Double mttrMinutes,
                          int flakyCommits, int red, Instant lastSync) {}

    private final RunSource source;
    private final WorkflowRunRepository runs;
    private final AlertRepository alerts;
    private final MonitorProperties props;
    private final Clock clock;
    private volatile Instant lastSync;

    public MonitorService(RunSource source, WorkflowRunRepository runs, AlertRepository alerts, MonitorProperties props, Optional<Clock> clock) {
        this.source = source;
        this.runs = runs;
        this.alerts = alerts;
        this.props = props;
        this.clock = clock.orElse(Clock.systemUTC());
    }

    @Scheduled(fixedDelayString = "${monitor.sync-interval-ms}", initialDelay = 3000)
    public void scheduled() {
        SyncResult r = sync();
        log.info("Sync: {} repos, {} runs, {} alerts, errors={}", r.repos(), r.runs(), r.alerts(), r.errors());
    }

    public synchronized SyncResult sync() {
        Instant since = clock.instant().minus(props.syncDays(), ChronoUnit.DAYS);
        int n = 0;
        List<String> errors = new ArrayList<>();
        for (String repo : props.repoList()) {
            try {
                List<WorkflowRun> fetched = source.fetch(repo, since);
                runs.saveAll(fetched);
                n += fetched.size();
            } catch (Exception e) {
                errors.add(repo + ": " + e.getMessage());
            }
        }
        lastSync = clock.instant();
        return new SyncResult(props.repoList().size(), n, errors, raiseAlerts());
    }

    public List<WorkflowHealth> health() {
        return MetricsCalculator.compute(runs.findByCreatedAtAfterOrderByCreatedAtAsc(clock.instant().minus(props.syncDays(), ChronoUnit.DAYS)),
                clock.instant(), 14);
    }

    public Summary summary() {
        List<WorkflowHealth> h = health();
        int total = h.stream().mapToInt(WorkflowHealth::runs).sum();
        int failed = h.stream().mapToInt(WorkflowHealth::failures).sum();
        List<Long> p50s = h.stream().map(WorkflowHealth::p50Seconds).filter(Objects::nonNull).sorted().toList();
        OptionalDouble mttr = h.stream().map(WorkflowHealth::mttrMinutes).filter(Objects::nonNull).mapToDouble(d -> d).average();
        return new Summary(h.size(), total, total == 0 ? 1 : Math.round((total - failed) * 1000.0 / total) / 1000.0,
                p50s.isEmpty() ? null : p50s.get(p50s.size() / 2), mttr.isPresent() ? Math.round(mttr.getAsDouble() * 10) / 10.0 : null,
                h.stream().mapToInt(WorkflowHealth::flakyCommits).sum(), (int) h.stream().filter(w -> w.redSince() != null).count(), lastSync);
    }

    public List<WorkflowRun> recentFailures() {
        return runs.findByCreatedAtAfterOrderByCreatedAtAsc(clock.instant().minus(7, ChronoUnit.DAYS)).stream()
                .filter(WorkflowRun::failed).sorted(Comparator.comparing(WorkflowRun::getCreatedAt).reversed()).limit(30).toList();
    }

    int raiseAlerts() {
        int created = 0;
        for (WorkflowHealth w : health()) {
            if (w.redSince() == null || Duration.between(w.redSince(), clock.instant()).toHours() < props.redAlertHours()) continue;
            String key = w.repo() + "|" + w.workflow() + "|" + w.redSince();
            if (alerts.existsByDedupeKey(key)) continue;
            long hours = Duration.between(w.redSince(), clock.instant()).toHours();
            Alert a = new Alert(w.repo(), w.workflow(), "%s · %s has been red on the default branch for %dh%s".formatted(
                    w.repo(), w.workflow(), hours, w.lastFailureUrl() == null ? "" : " → " + w.lastFailureUrl()), key);
            a.setDelivery(deliver(a.getMessage()));
            alerts.save(a);
            created++;
        }
        return created;
    }

    private String deliver(String text) {
        if (props.webhookUrl() == null || props.webhookUrl().isBlank()) {
            log.warn("ALERT {}", text);
            return "logged";
        }
        try {
            RestClient.create().post().uri(props.webhookUrl()).body(Map.of("text", text)).retrieve().toBodilessEntity();
            return "webhook";
        } catch (Exception e) {
            return "webhook failed: " + e.getMessage();
        }
    }

    public List<Alert> alerts() { return alerts.findTop50ByOrderByCreatedAtDesc(); }
}
