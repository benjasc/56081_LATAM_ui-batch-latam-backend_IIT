package com.equifax.ic.ui.batch.latam.backend.domain.status;

import java.util.Arrays;
import java.util.Optional;

/**
 * Lifecycle of a batch process. Codes match the rows of the {@code batch_status} table.
 */
public enum BatchProcessStatus {
    PENDING("001"),
    VALIDATION("002"),
    EXECUTION("003"),
    FINISHED("004"),
    CANCELLED("005"),
    EXPIRED("006");

    private final String code;

    BatchProcessStatus(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }

    public boolean isTerminal() {
        return this == CANCELLED || this == EXPIRED;
    }

    public static Optional<BatchProcessStatus> fromCode(String code) {
        return Arrays.stream(values()).filter(status -> status.code.equals(code)).findFirst();
    }

    /**
     * Statuses only move forward (PENDING -> VALIDATION -> EXECUTION -> FINISHED -> EXPIRED);
     * any status before FINISHED may be cancelled.
     */
    public boolean canTransitionTo(BatchProcessStatus target) {
        if (isTerminal() || target == this) {
            return false;
        }
        if (target == EXPIRED) {
            return this == FINISHED;
        }
        if (this == FINISHED) {
            return false;
        }
        return target == CANCELLED || target.ordinal() > ordinal();
    }
}
