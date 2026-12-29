package com.shritej.cihealth.domain;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WorkflowRunRepository extends JpaRepository<WorkflowRun, Long> {
    List<WorkflowRun> findByCreatedAtAfterOrderByCreatedAtAsc(Instant after);
    List<WorkflowRun> findByRepoAndCreatedAtAfterOrderByCreatedAtAsc(String repo, Instant after);
}
