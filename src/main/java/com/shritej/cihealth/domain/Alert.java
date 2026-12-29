package com.shritej.cihealth.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A "red for too long" alert. {@code dedupeKey} = repo|workflow|first-failing-run-id so each red streak alerts once. */
@Entity
public class Alert {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    private String repo;
    private String workflow;
    @Column(length = 500) private String message;
    private Instant createdAt = Instant.now();
    @Column(unique = true) private String dedupeKey;
    private String delivery;

    protected Alert() {}

    public Alert(String repo, String workflow, String message, String dedupeKey) {
        this.repo = repo;
        this.workflow = workflow;
        this.message = message;
        this.dedupeKey = dedupeKey;
    }

    public Long getId() { return id; }
    public String getRepo() { return repo; }
    public String getWorkflow() { return workflow; }
    public String getMessage() { return message; }
    public Instant getCreatedAt() { return createdAt; }
    public String getDedupeKey() { return dedupeKey; }
    public String getDelivery() { return delivery; }
    public void setDelivery(String d) { delivery = d; }
}
