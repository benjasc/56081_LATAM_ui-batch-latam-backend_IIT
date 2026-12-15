package com.equifax.ic.ui.batch.latam.backend.repository;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface BatchStatusRepository extends JpaRepository<BatchStatus, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<BatchStatus> findByCode(String code);

    Optional<BatchStatus> readByCode(String code);
}
