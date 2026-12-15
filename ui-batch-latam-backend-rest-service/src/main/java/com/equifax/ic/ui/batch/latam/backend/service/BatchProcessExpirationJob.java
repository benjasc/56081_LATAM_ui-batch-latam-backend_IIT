package com.equifax.ic.ui.batch.latam.backend.service;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import com.equifax.ic.ui.batch.latam.backend.domain.status.BatchProcessStatus;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchProcessRepository;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchStatusRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * Moves finished processes to EXPIRED once their results have been available for the configured time.
 */
@Component
public class BatchProcessExpirationJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(BatchProcessExpirationJob.class);

    private final BatchProcessRepository processes;
    private final BatchStatusRepository statuses;
    private final Duration expireAfter;
    private final Clock clock;

    public BatchProcessExpirationJob(BatchProcessRepository processes, BatchStatusRepository statuses,
                                     @Value("${batch.expiration.after:P1D}") Duration expireAfter) {
        this.processes = processes;
        this.statuses = statuses;
        this.expireAfter = expireAfter;
        this.clock = Clock.systemUTC();
    }

    @Scheduled(cron = "${batch.expiration.cron:0 0 9 * * *}", zone = "${batch.expiration.zone:UTC}")
    @Transactional
    public int expireFinishedProcesses() {
        BatchStatus finished = statuses.readByCode(BatchProcessStatus.FINISHED.code()).orElse(null);
        BatchStatus expired = statuses.readByCode(BatchProcessStatus.EXPIRED.code()).orElse(null);
        if (finished == null || expired == null) {
            LOGGER.error("Cannot expire batch processes: status {} or {} is not configured",
                    BatchProcessStatus.FINISHED.code(), BatchProcessStatus.EXPIRED.code());
            return 0;
        }
        Instant now = clock.instant();
        int updated = processes.moveStatusOlderThan(finished, expired, Date.from(now.minus(expireAfter)),
                Date.from(now));
        LOGGER.info("Expired {} finished batch processes", updated);
        return updated;
    }
}
