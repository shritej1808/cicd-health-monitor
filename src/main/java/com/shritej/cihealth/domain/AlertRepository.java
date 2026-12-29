package com.shritej.cihealth.domain;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    boolean existsByDedupeKey(String key);
    List<Alert> findTop50ByOrderByCreatedAtDesc();
}
