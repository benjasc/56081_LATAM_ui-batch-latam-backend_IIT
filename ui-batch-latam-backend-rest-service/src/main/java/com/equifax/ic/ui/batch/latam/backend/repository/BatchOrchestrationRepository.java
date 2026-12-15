package com.equifax.ic.ui.batch.latam.backend.repository;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOrchestration;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BatchOrchestrationRepository extends JpaRepository<BatchOrchestration, Long> {
    Optional<BatchOrchestration> findByNameIgnoreCase(String name);
}
