package com.shritej.cihealth.source;

import com.shritej.cihealth.domain.WorkflowRun;
import java.time.Instant;
import java.util.List;

/** Supplies workflow runs for one repo created at or after {@code since}. Must be safe to call repeatedly (upsert by id). */
public interface RunSource {
    List<WorkflowRun> fetch(String repo, Instant since);
}
