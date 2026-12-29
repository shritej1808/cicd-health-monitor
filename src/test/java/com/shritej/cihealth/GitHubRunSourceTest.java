package com.shritej.cihealth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.shritej.cihealth.source.GitHubRunSource;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GitHubRunSourceTest {
    @Test
    void mapsRunsAndDefaultBranch() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://api.github.com/repos/o/r")).andExpect(header("Authorization", "Bearer t"))
                .andRespond(withSuccess("{\"default_branch\":\"trunk\"}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.startsWith("https://api.github.com/repos/o/r/actions/runs?per_page=100&page=1&created=%3E%3D2026-03-01")))
                .andRespond(withSuccess("""
                        {"total_count":2,"workflow_runs":[
                         {"id":11,"name":"CI","head_branch":"trunk","head_sha":"abc","event":"push","status":"completed","conclusion":"success",
                          "run_attempt":2,"created_at":"2026-03-02T10:00:00Z","run_started_at":"2026-03-02T10:00:20Z","updated_at":"2026-03-02T10:05:20Z","html_url":"u1"},
                         {"id":12,"name":"CI","head_branch":"dev","head_sha":"def","event":"pull_request","status":"in_progress","conclusion":null,
                          "run_attempt":1,"created_at":"2026-03-02T11:00:00Z","run_started_at":null,"updated_at":"2026-03-02T11:00:05Z","html_url":"u2"}]}
                        """, MediaType.APPLICATION_JSON));
        var props = new MonitorProperties("github", List.of("o/r"), new MonitorProperties.GitHub("t", "https://api.github.com"), 30, 1, 2, null);
        var runs = new GitHubRunSource(builder, props).fetch("o/r", Instant.parse("2026-03-01T05:00:00Z"));
        server.verify();
        assertThat(runs).hasSize(2);
        assertThat(runs.get(0).isDefaultBranch()).isTrue();
        assertThat(runs.get(0).getRunAttempt()).isEqualTo(2);
        assertThat(runs.get(0).duration().toSeconds()).isEqualTo(300);
        assertThat(runs.get(1).getConclusion()).isNull();
        assertThat(runs.get(1).isDefaultBranch()).isFalse();
    }
}
