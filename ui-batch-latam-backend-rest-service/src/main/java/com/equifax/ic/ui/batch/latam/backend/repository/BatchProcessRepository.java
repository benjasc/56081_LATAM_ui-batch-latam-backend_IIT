package com.equifax.ic.ui.batch.latam.backend.repository;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Optional;

public interface BatchProcessRepository extends JpaRepository<BatchProcess, Long>, JpaSpecificationExecutor<BatchProcess> {
    @Override
    @EntityGraph(attributePaths = {"batchStatus", "batchUserDetail.batchOrganization",
            "batchUserDetail.batchOrchestration", "batchUserDetail.batchUser"})
    List<BatchProcess> findAll(Specification<BatchProcess> specification, Sort sort);

    @EntityGraph(attributePaths = {"batchStatus", "batchUserDetail.batchOrganization",
            "batchUserDetail.batchOrchestration", "batchUserDetail.batchUser"})
    @Query("""
            select p from BatchProcess p
            join p.batchUserDetail d
            where d.batchUser.userId = :userId
              and lower(d.batchOrganization.name) = lower(:organization)
              and lower(d.batchOrchestration.name) = lower(:orchestration)
            order by p.id desc
            """)
    List<BatchProcess> findForUser(@Param("userId") String userId,
                                   @Param("organization") String organization,
                                   @Param("orchestration") String orchestration);

    boolean existsByUniqueFileName(String uniqueFileName);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from BatchProcess p where p.inputValidationInstanceId = :instanceId "
            + "or p.batchInstanceId = :instanceId")
    Optional<BatchProcess> lockByInstanceId(@Param("instanceId") String instanceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from BatchProcess p where p.inputValidationInstanceId = :instanceId")
    Optional<BatchProcess> lockByInputValidationInstanceId(@Param("instanceId") String instanceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from BatchProcess p where p.uniqueFileName in :names")
    List<BatchProcess> lockByUniqueFileNameIn(@Param("names") Collection<String> names);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update BatchProcess p set p.batchStatus = :target, p.statusUpdatedAt = :now
            where p.batchStatus = :source
              and coalesce(p.statusUpdatedAt, p.processEndDate, p.createdAt) < :cutoff
            """)
    int moveStatusOlderThan(@Param("source") BatchStatus source, @Param("target") BatchStatus target,
                            @Param("cutoff") Date cutoff, @Param("now") Date now);
}
