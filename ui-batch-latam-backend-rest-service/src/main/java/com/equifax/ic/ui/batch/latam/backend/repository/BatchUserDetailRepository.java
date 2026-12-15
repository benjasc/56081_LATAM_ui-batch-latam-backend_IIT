package com.equifax.ic.ui.batch.latam.backend.repository;

import java.util.List;

import org.springframework.data.repository.query.Param;

import org.springframework.data.jpa.repository.Query;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUser;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUserDetail;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BatchUserDetailRepository extends JpaRepository<BatchUserDetail, Long> {
    Optional<BatchUserDetail> findByBatchUserIdAndBatchOrganizationIdAndBatchOrchestrationId(
            Long userId, Long organizationId, Long orchestrationId);

    /** Usuarios que tienen al menos un proceso en la organización y orquestación (sin distinguir mayúsculas). */
    @Query("""
            select distinct u from BatchUserDetail d
            join d.batchUser u
            where lower(d.batchOrganization.name) = lower(:organization)
              and lower(d.batchOrchestration.name) = lower(:orchestration)
              and exists (select p.id from BatchProcess p where p.batchUserDetail = d)
            """)
    List<BatchUser> findUsersWithProcesses(@Param("organization") String organization,
                                           @Param("orchestration") String orchestration);
}
