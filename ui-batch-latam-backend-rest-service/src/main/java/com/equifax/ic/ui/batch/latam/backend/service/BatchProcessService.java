package com.equifax.ic.ui.batch.latam.backend.service;

import java.util.Comparator;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.BatchUserResponse;

import com.equifax.ic.ui.batch.latam.backend.domain.dto.BatchProcessResponse;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOrganization;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOrchestration;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcessDetail;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUser;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUserDetail;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchOrganizationRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchOrchestrationRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchProcessRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchProcessDetailRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchStatusRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchUserDetailRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@Service
public class BatchProcessService {
    private static final Logger LOGGER = LoggerFactory.getLogger(BatchProcessService.class);
    private static final String PENDING_STATUS_CODE = "001";

    private final BatchStatusRepository statuses;
    private final BatchOrganizationRepository organizations;
    private final BatchOrchestrationRepository orchestrations;
    private final BatchUserRepository users;
    private final BatchUserDetailRepository userDetails;
    private final BatchProcessRepository processes;
    private final BatchProcessDetailRepository processDetails;

    public BatchProcessService(BatchStatusRepository statuses, BatchOrganizationRepository organizations,
                               BatchOrchestrationRepository orchestrations, BatchUserRepository users,
                               BatchUserDetailRepository userDetails, BatchProcessRepository processes,
                               BatchProcessDetailRepository processDetails) {
        this.statuses = statuses;
        this.organizations = organizations;
        this.orchestrations = orchestrations;
        this.users = users;
        this.userDetails = userDetails;
        this.processes = processes;
        this.processDetails = processDetails;
    }

    public void pubsubEvent(String message) {
        LOGGER.info("Pub/Sub message received. Payload: {}",
                message.replace("\\", "\\\\").replace("\r", "\\r").replace("\n", "\\n"));
    }

    @Transactional(readOnly = true)
    public List<BatchProcessResponse> list(String userId, String organizationName, String orchestrationName) {
        return processes.findForUser(userId, organizationName, orchestrationName).stream()
                .map(BatchProcessResponse::from)
                .toList();
    }

    /**
     * Busca procesos por fecha de creación.
     *
     * @param userId usuario cuyos procesos se buscan; {@code null} = todos los usuarios (solo administradores,
     *               lo valida el controlador)
     */
    @Transactional(readOnly = true)
    public List<BatchProcessResponse> search(String userId, String organizationName, String orchestrationName,
                                             Date startDate, Date endDate, boolean endExclusive) {
        Specification<BatchProcess> filters = (root, query, builder) -> {
            Join<BatchProcess, BatchUserDetail> detail = root.join("batchUserDetail");
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(builder.equal(builder.lower(detail.get("batchOrganization").get("name")),
                    organizationName.toLowerCase(Locale.ROOT)));
            predicates.add(builder.equal(builder.lower(detail.get("batchOrchestration").get("name")),
                    orchestrationName.toLowerCase(Locale.ROOT)));
            if (userId != null) {
                predicates.add(builder.equal(detail.get("batchUser").get("userId"), userId));
            }
            if (startDate != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("createdAt"), startDate));
            }
            if (endDate != null) {
                predicates.add(endExclusive ? builder.lessThan(root.get("createdAt"), endDate)
                        : builder.lessThanOrEqualTo(root.get("createdAt"), endDate));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
        return processes.findAll(filters, Sort.by(Sort.Direction.DESC, "id")).stream()
                .map(BatchProcessResponse::from)
                .toList();
    }

    /** Usuarios con procesos en la organización y orquestación, ordenados por nombre (y luego por userId). */
    @Transactional(readOnly = true)
    public List<BatchUserResponse> listUsers(String organizationName, String orchestrationName) {
        return userDetails.findUsersWithProcesses(organizationName, orchestrationName).stream()
                .map(BatchUserResponse::from)
                .sorted(Comparator.comparing((BatchUserResponse u) -> u.name() == null ? "" : u.name(),
                                String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(BatchUserResponse::userId))
                .toList();
    }

    @Transactional
    public BatchProcess create(String organizationName, String orchestrationName, String userId,
                               String userName, boolean admin, String fileName, String uniqueFileName,
                               int recordsQuantity) {
        // Serialize find-or-create operations that share the existing pending status row.
        BatchStatus status = statuses.findByCode(PENDING_STATUS_CODE).orElseThrow(() -> {
            LOGGER.error("Cannot create batch process: pending status code {} is missing", PENDING_STATUS_CODE);
            return new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Pending batch status is not configured");
        });
        if (processes.existsByUniqueFileName(uniqueFileName)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "uniqueFileName is already registered");
        }

        BatchOrganization organization = organizations.findByNameIgnoreCase(organizationName).orElseGet(() -> {
            BatchOrganization entity = new BatchOrganization();
            entity.setName(organizationName);
            return organizations.save(entity);
        });
        BatchOrchestration orchestration = orchestrations.findByNameIgnoreCase(orchestrationName).orElseGet(() -> {
            BatchOrchestration entity = new BatchOrchestration();
            entity.setName(orchestrationName);
            return orchestrations.save(entity);
        });
        BatchUser userToSave = users.findByUserId(userId).orElseGet(() -> {
            BatchUser entity = new BatchUser();
            entity.setUserId(userId);
            return entity;
        });
        if (userName != null) {
            userToSave.setName(userName);
        }
        Date now = new Date();
        userToSave.setAdmin(admin);
        userToSave.setLastAccess(now);
        BatchUser user = users.save(userToSave);
        BatchUserDetail detail = userDetails.findByBatchUserIdAndBatchOrganizationIdAndBatchOrchestrationId(
                user.getId(), organization.getId(), orchestration.getId()).orElseGet(() -> {
            BatchUserDetail entity = new BatchUserDetail();
            entity.setBatchUser(user);
            entity.setBatchOrganization(organization);
            entity.setBatchOrchestration(orchestration);
            return userDetails.save(entity);
        });
        BatchProcess process = new BatchProcess();
        process.setFileName(fileName);
        process.setUniqueFileName(uniqueFileName);
        process.setRecordsQuantity(recordsQuantity);
        process.setCreatedAt(now);
        process.setStatusUpdatedAt(now);
        process.setBatchStatus(status);
        process.setBatchUserDetail(detail);
        BatchProcess savedProcess = processes.save(process);
        BatchProcessDetail processDetail = new BatchProcessDetail();
        processDetail.setBatchProcess(savedProcess);
        processDetail.setCreatedAt(now);
        processDetails.save(processDetail);
        return savedProcess;
    }
}
