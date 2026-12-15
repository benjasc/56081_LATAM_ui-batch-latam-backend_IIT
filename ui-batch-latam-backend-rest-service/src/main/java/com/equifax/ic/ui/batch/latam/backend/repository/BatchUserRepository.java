package com.equifax.ic.ui.batch.latam.backend.repository;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BatchUserRepository extends JpaRepository<BatchUser, Long> {
    Optional<BatchUser> findByUserId(String userId);
}
