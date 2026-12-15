package com.equifax.ic.ui.batch.latam.backend.domain;

import com.equifax.ic.ui.batch.latam.backend.domain.status.BatchProcessStatus;
import org.junit.jupiter.api.Test;

import static com.equifax.ic.ui.batch.latam.backend.domain.status.BatchProcessStatus.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BatchProcessStatusTest {

    @Test
    void mapsCodes() {
        assertEquals(VALIDATION, BatchProcessStatus.fromCode("002").orElseThrow());
        assertTrue(BatchProcessStatus.fromCode("999").isEmpty());
        assertEquals("006", EXPIRED.code());
    }

    @Test
    void onlyMovesForward() {
        assertTrue(PENDING.canTransitionTo(VALIDATION));
        assertTrue(PENDING.canTransitionTo(EXECUTION));
        assertTrue(EXECUTION.canTransitionTo(FINISHED));
        assertTrue(EXECUTION.canTransitionTo(CANCELLED));
        assertTrue(FINISHED.canTransitionTo(EXPIRED));
        assertFalse(EXECUTION.canTransitionTo(VALIDATION));
        assertFalse(EXECUTION.canTransitionTo(EXECUTION));
        assertFalse(FINISHED.canTransitionTo(CANCELLED));
        assertFalse(EXECUTION.canTransitionTo(EXPIRED));
        assertFalse(CANCELLED.canTransitionTo(FINISHED));
        assertFalse(EXPIRED.canTransitionTo(CANCELLED));
    }
}
