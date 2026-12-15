package com.equifax.ic.ui.batch.latam.backend.repository;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcessDetail;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BatchProcessDetailRepository extends JpaRepository<BatchProcessDetail, Long> {
    boolean existsByEventId(String eventId);
}
