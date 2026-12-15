package com.equifax.ic.ui.batch.latam.backend.messaging;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcessDetail;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import com.equifax.ic.ui.batch.latam.backend.domain.status.BatchProcessStatus;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchProcessDetailRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchProcessRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchStatusRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Applies batch lifecycle events to the matching {@link BatchProcess}.
 *
 * <p>Events only carry the execution instanceId, so the first event of each execution is linked to
 * its process through the files stored in the execution inbound folder:
 * <ul>
 *     <li>inputValidation receives the file uploaded by the UI ({@code <uniqueFileName>.rle});</li>
 *     <li>batchProcess receives a file whose name ends with the inputValidation instanceId.</li>
 * </ul>
 * Once linked, later events are resolved from the database without reading the bucket.
 */
@Service
public class BatchEventProcessor {
    private static final Logger LOGGER = LoggerFactory.getLogger(BatchEventProcessor.class);
    private static final String STORED_FILE_SUFFIX = ".rle";
    private static final Pattern TRAILING_INSTANCE_ID = Pattern.compile("(\\d+-[a-z0-9]+)$");

    public enum Outcome { APPLIED, RECORDED, DUPLICATE, IGNORED }

    private final BatchProcessRepository processes;
    private final BatchProcessDetailRepository details;
    private final BatchStatusRepository statuses;
    private final ExecutionFileLocator fileLocator;
    private final BatchEventProperties properties;

    public BatchEventProcessor(BatchProcessRepository processes, BatchProcessDetailRepository details,
                               BatchStatusRepository statuses, ExecutionFileLocator fileLocator,
                               BatchEventProperties properties) {
        this.processes = processes;
        this.details = details;
        this.statuses = statuses;
        this.fileLocator = fileLocator;
        this.properties = properties;
    }

    @Transactional
    public Outcome process(BatchEvent event) {
        if (details.existsByEventId(event.eventId())) {
            return Outcome.DUPLICATE;
        }
        Optional<BatchProcess> found = findProcess(event);
        if (found.isEmpty()) {
            return Outcome.IGNORED;
        }
        BatchProcess process = found.get();
        saveDetail(event, process);

        Optional<BatchProcessStatus> target = targetStatus(event);
        BatchProcessStatus current = BatchProcessStatus.fromCode(process.getBatchStatus().getCode())
                .orElse(BatchProcessStatus.PENDING);
        if (target.isEmpty() || !mayChange(event, current, target.get())) {
            return Outcome.RECORDED;
        }
        applyStatus(process, target.get(), event);
        LOGGER.info("Batch process {} moved from {} to {} by event {} ({})", process.getId(), current,
                target.get(), event.eventId(), event.type());
        return Outcome.APPLIED;
    }

    private Optional<BatchProcess> findProcess(BatchEvent event) {
        Optional<BatchProcess> linked = processes.lockByInstanceId(event.instanceId());
        if (linked.isPresent() || event.category() == BatchEvent.Category.OTHER) {
            return linked;
        }
        if (event.buCode() == null || event.organization() == null || event.orchestration() == null) {
            LOGGER.warn("Event {} has no buCode/dagName; cannot locate its process", event.eventId());
            return Optional.empty();
        }
        return switch (event.processType()) {
            case INPUT_VALIDATION -> linkInputValidation(event);
            case BATCH_PROCESS -> linkBatchProcess(event);
            case UNKNOWN -> Optional.empty();
        };
    }

    private Optional<BatchProcess> linkInputValidation(BatchEvent event) {
        String orchestration = event.orchestration().endsWith(properties.getInputValidationSuffix())
                ? event.orchestration()
                : event.orchestration() + properties.getInputValidationSuffix();
        List<String> names = inboundFiles(event, orchestration).stream()
                .map(BatchEventProcessor::stripStoredSuffix)
                .toList();
        if (names.isEmpty()) {
            LOGGER.warn("No inbound file found for inputValidation instance {}", event.instanceId());
            return Optional.empty();
        }
        List<BatchProcess> candidates = processes.lockByUniqueFileNameIn(names).stream()
                .filter(p -> p.getInputValidationInstanceId() == null
                        || p.getInputValidationInstanceId().equals(event.instanceId()))
                .toList();
        if (candidates.size() != 1) {
            LOGGER.warn("Expected one process for inputValidation instance {} (files {}), found {}",
                    event.instanceId(), names, candidates.size());
            return Optional.empty();
        }
        BatchProcess process = candidates.get(0);
        process.setInputValidationInstanceId(event.instanceId());
        LOGGER.info("Batch process {} linked to inputValidation instance {}", process.getId(), event.instanceId());
        return Optional.of(process);
    }

    private Optional<BatchProcess> linkBatchProcess(BatchEvent event) {
        String marker = event.organization() + "-" + event.orchestration();
        for (String file : inboundFiles(event, event.orchestration())) {
            Optional<String> ivInstanceId = inputValidationInstanceId(stripStoredSuffix(file), marker);
            if (ivInstanceId.isEmpty()) {
                continue;
            }
            Optional<BatchProcess> process = processes.lockByInputValidationInstanceId(ivInstanceId.get());
            if (process.isPresent() && process.get().getBatchInstanceId() == null) {
                process.get().setBatchInstanceId(event.instanceId());
                LOGGER.info("Batch process {} linked to batchProcess instance {}", process.get().getId(),
                        event.instanceId());
                return process;
            }
        }
        LOGGER.warn("No process found for batchProcess instance {}", event.instanceId());
        return Optional.empty();
    }

    // e.g. BATHICLAT62161UAT_ecicprodubanco-produbanco20261208211938637673891-7dzfe -> 20261208211938637673891-7dzfe
    static Optional<String> inputValidationInstanceId(String fileName, String marker) {
        int index = fileName.lastIndexOf(marker);
        if (index >= 0) {
            String rest = fileName.substring(index + marker.length());
            if (!rest.isBlank()) {
                return Optional.of(rest);
            }
        }
        Matcher matcher = TRAILING_INSTANCE_ID.matcher(fileName);
        return matcher.find() ? Optional.of(matcher.group(1)) : Optional.empty();
    }

    private List<String> inboundFiles(BatchEvent event, String orchestration) {
        String bucket = properties.bucket(event.buCode());
        String prefix = properties.inboundPath(event.organization(), orchestration, event.instanceId());
        return fileLocator.inboundFileNames(bucket, prefix);
    }

    private static String stripStoredSuffix(String name) {
        return name.endsWith(STORED_FILE_SUFFIX)
                ? name.substring(0, name.length() - STORED_FILE_SUFFIX.length())
                : name;
    }

    private static Optional<BatchProcessStatus> targetStatus(BatchEvent event) {
        boolean batch = event.processType() == BatchEvent.ProcessType.BATCH_PROCESS;
        boolean inputValidation = event.processType() == BatchEvent.ProcessType.INPUT_VALIDATION;
        return switch (event.category()) {
            case START -> inputValidation ? Optional.of(BatchProcessStatus.VALIDATION)
                    : batch ? Optional.of(BatchProcessStatus.EXECUTION) : Optional.empty();
            // TODO: define how the end of inputValidation reports a rejected file (005).
            case END -> batch ? Optional.of(BatchProcessStatus.FINISHED) : Optional.empty();
            case FAILED -> Optional.of(BatchProcessStatus.CANCELLED);
            case OTHER -> Optional.empty();
        };
    }

    // Late inputValidation events must not overwrite a process that batchProcess already advanced.
    private static boolean mayChange(BatchEvent event, BatchProcessStatus current, BatchProcessStatus target) {
        if (event.processType() == BatchEvent.ProcessType.INPUT_VALIDATION
                && current != BatchProcessStatus.PENDING && current != BatchProcessStatus.VALIDATION) {
            return false;
        }
        return current.canTransitionTo(target);
    }

    private void applyStatus(BatchProcess process, BatchProcessStatus target, BatchEvent event) {
        BatchStatus status = statuses.readByCode(target.code())
                .orElseThrow(() -> new IllegalStateException("Batch status " + target.code() + " is not configured"));
        Date when = Date.from(event.occurredAt() != null ? event.occurredAt() : new Date().toInstant());
        process.setBatchStatus(status);
        process.setStatusUpdatedAt(when);
        switch (target) {
            case EXECUTION -> process.setProcessDate(when);
            case FINISHED, CANCELLED -> process.setProcessEndDate(when);
            default -> { }
        }
    }

    private void saveDetail(BatchEvent event, BatchProcess process) {
        BatchProcessDetail detail = new BatchProcessDetail();
        detail.setEventId(event.eventId());
        detail.setInstanceId(event.instanceId());
        detail.setProcessType(event.processType().name());
        detail.setType(event.type());
        detail.setMessage(event.payload());
        detail.setCreatedAt(new Date());
        detail.setBatchProcess(process);
        details.save(detail);
    }
}
