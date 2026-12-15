package com.equifax.ic.ui.batch.latam.backend.domain.dto;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUser;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUserDetail;

import java.time.Instant;
import java.util.Date;

public record BatchProcessResponse(Long id, String fileName, String fileProcess, Integer recordsQuantity,
                                   Instant createdAt, Instant processDate, Instant processEndDate,
                                   String uniqueFileName, Instant statusUpdatedAt, String statusCode, String status, String organization, String orchestration,
                                   Boolean hasErrors, String errorFilename, Boolean hasSuccess, String successFilename,
                                   String userId, String userName) {
    public static BatchProcessResponse from(BatchProcess process) {
        BatchStatus status = process.getBatchStatus();
        BatchUserDetail detail = process.getBatchUserDetail();
        BatchUser user = detail.getBatchUser();
        return new BatchProcessResponse(process.getId(), process.getFileName(), process.getFileProcess(),
                process.getRecordsQuantity(), toInstant(process.getCreatedAt()), toInstant(process.getProcessDate()),
                toInstant(process.getProcessEndDate()), process.getUniqueFileName(),
                toInstant(process.getStatusUpdatedAt()),
                status == null ? null : status.getCode(), status == null ? null : status.getName(),
                detail.getBatchOrganization().getName(), detail.getBatchOrchestration().getName(),
                process.getHasErrors(), process.getErrorFilename(), process.getHasSuccess(), process.getSuccessFilename(),
                user == null ? null : user.getUserId(), user == null ? null : user.getName());
    }

    private static Instant toInstant(Date date) {
        return date == null ? null : date.toInstant();
    }
}
