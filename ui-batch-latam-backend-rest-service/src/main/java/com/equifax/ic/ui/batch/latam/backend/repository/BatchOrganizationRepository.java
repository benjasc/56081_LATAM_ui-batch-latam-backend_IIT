package com.equifax.ic.ui.batch.latam.backend.repository;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOrganization;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BatchOrganizationRepository extends JpaRepository<BatchOrganization, Long> {
    Optional<BatchOrganization> findByNameIgnoreCase(String name);
}
