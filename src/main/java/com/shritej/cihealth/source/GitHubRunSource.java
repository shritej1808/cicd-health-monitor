package com.shritej.cihealth.source;

import com.fasterxml.jackson.databind.JsonNode;
import com.shritej.cihealth.MonitorProperties;
import com.shritej.cihealth.domain.WorkflowRun;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * GitHub REST: GET /repos/{repo} (default branch, cached) and GET /repos/{repo}/actions/runs?created=>=date&per_page=100&page=N.
 * Stops at 10 pages (1000 runs) per sync to stay well inside rate limits (5000/h with a token, 60/h without).
 */
@Component
@ConditionalOnProperty(name = "monitor.source", havingValue = "github")
public class GitHubRunSource implements RunSource {
    private static final Logger log = LoggerFactory.getLogger(GitHubRunSource.class);
    private final RestClient http;
    private final Map<String, String> defaultBranches = new ConcurrentHashMap<>();

    public GitHubRunSource(RestClient.Builder builder, MonitorProperties props) {
        RestClient.Builder b = builder.baseUrl(props.github().apiUrl())
                .defaultHeader("Accept", "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        String token = props.github().token();
        if (token != null && !token.isBlank()) b.defaultHeader("Authorization", "Bearer " + token);
        this.http = b.build();
    }

    public List<WorkflowRun> fetch(String repo, Instant since) {
        String def = defaultBranches.computeIfAbsent(repo, r -> http.get().uri("/repos/{owner}/{name}", r.split("/")[0], r.split("/")[1])
                .retrieve().body(JsonNode.class).path("default_branch").asText("main"));
        String created = ">=" + since.atZone(ZoneOffset.UTC).toLocalDate();
        List<WorkflowRun> out = new ArrayList<>();
        for (int p = 1; p <= 10; p++) {
            final int page = p;
            JsonNode body = http.get().uri(u -> u.path("/repos/{owner}/{name}/actions/runs")
                    .queryParam("per_page", 100).queryParam("page", page).queryParam("created", created).build(repo.split("/")[0], repo.split("/")[1]))
                    .retrieve().body(JsonNode.class);
            JsonNode runs = body.path("workflow_runs");
            runs.forEach(r -> out.add(map(repo, def, r)));
            if (runs.size() < 100) break;
        }
        log.info("GitHub {}: {} runs since {}", repo, out.size(), created);
        return out;
    }

    static WorkflowRun map(String repo, String defaultBranch, JsonNode r) {
        return new WorkflowRun(r.path("id").asLong(), repo, r.path("name").asText(), r.path("head_branch").asText(null),
                r.path("head_sha").asText(null), r.path("event").asText(null), r.path("status").asText(null),
                r.path("conclusion").isNull() ? null : r.path("conclusion").asText(null), r.path("run_attempt").asInt(1),
                ts(r, "created_at"), ts(r, "run_started_at"), ts(r, "updated_at"), r.path("html_url").asText(null),
                defaultBranch.equals(r.path("head_branch").asText()));
    }

    private static Instant ts(JsonNode n, String f) {
        String s = n.path(f).asText(null);
        return s == null || s.isBlank() ? null : Instant.parse(s);
    }
}
