package com.shritej.cihealth;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("monitor")
public record MonitorProperties(@DefaultValue("demo") String source, List<String> repos, @DefaultValue GitHub github,
                                @DefaultValue("30") int syncDays, @DefaultValue("600000") long syncIntervalMs,
                                @DefaultValue("2") int redAlertHours, String webhookUrl) {
    public record GitHub(String token, @DefaultValue("https://api.github.com") String apiUrl) {}

    public List<String> repoList() { return repos == null ? List.of() : repos.stream().map(String::trim).filter(s -> s.contains("/")).toList(); }
}
