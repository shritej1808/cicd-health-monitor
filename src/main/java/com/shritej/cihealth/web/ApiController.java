package com.shritej.cihealth.web;

import com.shritej.cihealth.MonitorProperties;
import com.shritej.cihealth.domain.Alert;
import com.shritej.cihealth.domain.WorkflowRun;
import com.shritej.cihealth.metrics.WorkflowHealth;
import com.shritej.cihealth.service.MonitorService;
import java.util.List;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ApiController {
    private final MonitorService monitor;
    private final MonitorProperties props;

    public ApiController(MonitorService monitor, MonitorProperties props) {
        this.monitor = monitor;
        this.props = props;
    }

    @GetMapping("/summary")
    public MonitorService.Summary summary() { return monitor.summary(); }

    @GetMapping("/workflows")
    public List<WorkflowHealth> workflows() { return monitor.health(); }

    @GetMapping("/failures")
    public List<WorkflowRun> failures() { return monitor.recentFailures(); }

    @GetMapping("/alerts")
    public List<Alert> alerts() { return monitor.alerts(); }

    @GetMapping("/config")
    public Map<String, Object> config() { return Map.of("source", props.source(), "repos", props.repoList(), "syncDays", props.syncDays()); }

    @PostMapping("/sync")
    public MonitorService.SyncResult sync() { return monitor.sync(); }
}
