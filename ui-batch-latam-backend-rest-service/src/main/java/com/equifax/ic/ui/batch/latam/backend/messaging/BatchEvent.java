package com.equifax.ic.ui.batch.latam.backend.messaging;

import java.time.Instant;
import java.util.Locale;

/**
 * Normalized view of a batch lifecycle event published by the processing platform.
 */
public record BatchEvent(String eventId, String type, Category category, ProcessType processType,
                         String instanceId, String buCode, String organization, String orchestration,
                         Instant occurredAt, String payload) {

    public enum Category {
        START, END, FAILED, OTHER;

        static Category fromType(String type) {
            String value = type.toLowerCase(Locale.ROOT);
            if (value.endsWith(".start")) {
                return START;
            }
            if (value.endsWith(".end")) {
                return END;
            }
            if (value.contains("error") || value.contains("fail")) {
                return FAILED;
            }
            return OTHER;
        }
    }

    public enum ProcessType {
        INPUT_VALIDATION, BATCH_PROCESS, UNKNOWN;

        static ProcessType fromValue(String value) {
            if ("inputValidation".equalsIgnoreCase(value)) {
                return INPUT_VALIDATION;
            }
            if ("batchProcess".equalsIgnoreCase(value)) {
                return BATCH_PROCESS;
            }
            return UNKNOWN;
        }
    }
}
