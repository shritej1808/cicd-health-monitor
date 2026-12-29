package com.shritej.cihealth.domain;

import jakarta.persistence.*;
import java.time.Duration;
import java.time.Instant;

/** One GitHub Actions workflow run (one row per run id; re-runs update run_attempt and the outcome in place). */
@Entity
@Table(name = "workflow_run", indexes = {@Index(columnList = "repo,workflow,createdAt"), @Index(columnList = "headSha")})
public class WorkflowRun {
    @Id private Long id;                 // GitHub run id
    @Column(nullable = false) private String repo;
    @Column(nullable = false) private String workflow;
    private String branch;
    private String headSha;
    private String event;
    private String status;               // queued | in_progress | completed
    private String conclusion;           // success | failure | cancelled | skipped | timed_out | ... (null while running)
    private int runAttempt;
    @Column(nullable = false) private Instant createdAt;
    private Instant startedAt;
    private Instant updatedAt;
    private String url;
    private boolean defaultBranch;

    public WorkflowRun() {}

    public WorkflowRun(Long id, String repo, String workflow, String branch, String headSha, String event, String status,
                       String conclusion, int runAttempt, Instant createdAt, Instant startedAt, Instant updatedAt, String url, boolean defaultBranch) {
        this.id = id; this.repo = repo; this.workflow = workflow; this.branch = branch; this.headSha = headSha; this.event = event;
        this.status = status; this.conclusion = conclusion; this.runAttempt = runAttempt; this.createdAt = createdAt;
        this.startedAt = startedAt; this.updatedAt = updatedAt; this.url = url; this.defaultBranch = defaultBranch;
    }

    public boolean completed() { return "completed".equals(status); }
    public boolean succeeded() { return completed() && "success".equals(conclusion); }
    /** Counted as a failure for health: failure or timed_out. cancelled/skipped/neutral are excluded from rates. */
    public boolean failed() { return completed() && ("failure".equals(conclusion) || "timed_out".equals(conclusion)); }
    public Duration duration() { return startedAt == null || updatedAt == null || !completed() ? null : Duration.between(startedAt, updatedAt); }
    public Duration queueTime() { return startedAt == null ? null : Duration.between(createdAt, startedAt); }

    public Long getId() { return id; }
    public String getRepo() { return repo; }
    public String getWorkflow() { return workflow; }
    public String getBranch() { return branch; }
    public String getHeadSha() { return headSha; }
    public String getEvent() { return event; }
    public String getStatus() { return status; }
    public String getConclusion() { return conclusion; }
    public int getRunAttempt() { return runAttempt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUrl() { return url; }
    public boolean isDefaultBranch() { return defaultBranch; }
}
