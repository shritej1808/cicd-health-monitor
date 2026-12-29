package com.shritej.cihealth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.shritej.cihealth.service.MonitorService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class DemoIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired MonitorService monitor;

    @Test
    void syncComputesHealthAndAlertsOnceForLongRedStreak() throws Exception {
        var first = monitor.sync();
        assertThat(first.repos()).isEqualTo(3);
        assertThat(first.runs()).isGreaterThan(100);
        assertThat(first.alerts()).isEqualTo(1);
        assertThat(monitor.sync().alerts()).isZero();

        mvc.perform(get("/api/summary")).andExpect(status().isOk())
                .andExpect(jsonPath("$.red").value(1))
                .andExpect(jsonPath("$.workflows").value(6));
        mvc.perform(get("/api/workflows")).andExpect(jsonPath("$[0].repo").value("shritej1808/cloud-cost-guardrail"))
                .andExpect(jsonPath("$[0].workflow").value("CI"))
                .andExpect(jsonPath("$[0].redSince").exists());
        mvc.perform(get("/api/alerts")).andExpect(jsonPath("$[0].message").value(org.hamcrest.Matchers.containsString("red on the default branch")));
    }
}
