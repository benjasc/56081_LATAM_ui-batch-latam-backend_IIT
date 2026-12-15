package com.equifax.ic.ui.batch.latam.backend.messaging;

import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BatchEventParserTest {
    private final BatchEventParser parser = new BatchEventParser();

    @Test
    void parsesARealInputValidationStartEvent() {
        String payload = """
                {"id":"2994278b-8e3b-483a-8a43-7314bc67875d","source":"global.process/airflow",
                "type":"gbp.core.event.email.job.start","data":{"profileId":"b2d70bf1",
                "instanceId":"20261208211938637673891-7dzfe","bu-code":"latam-parag",
                "eventTime":"2026-12-08 21:19:42.741371","bu":"latam-parag",
                "metadata":{"dagName":"ecicprodubanco_produbanco-iv_dag","pre_processing":"pre-processing",
                "processing":"processing","processType":"inputValidation"},
                "timeStamp":"2026-12-08T21:19:43.721595991"}}""";
        BatchEvent event = parser.parse("22738207649055576", Map.of("buCode", "latam-parag",
                "type", "gbp.core.event.email.job.start"), payload);

        assertEquals("2994278b-8e3b-483a-8a43-7314bc67875d", event.eventId());
        assertEquals(BatchEvent.Category.START, event.category());
        assertEquals(BatchEvent.ProcessType.INPUT_VALIDATION, event.processType());
        assertEquals("20261208211938637673891-7dzfe", event.instanceId());
        assertEquals("latam-parag", event.buCode());
        assertEquals("ecicprodubanco", event.organization());
        assertEquals("produbanco-iv", event.orchestration());
        assertEquals(Instant.parse("2026-12-08T21:19:43.721595991Z"), event.occurredAt());
    }

    @Test
    void fallsBackToPayloadValuesAndClassifiesTypes() {
        BatchEvent event = parser.parse("message-id", Map.of(), """
                {"type":"gbp.core.event.system.metrics.ingested","data":{"instanceId":"1-a","bu":"latam-ar",
                "metadata":{"dagName":"org_orch_name_dag","processType":"batchProcess"}}}""");
        assertEquals("message-id", event.eventId());
        assertEquals(BatchEvent.Category.OTHER, event.category());
        assertEquals(BatchEvent.ProcessType.BATCH_PROCESS, event.processType());
        assertEquals("latam-ar", event.buCode());
        assertEquals("org", event.organization());
        assertEquals("orch_name", event.orchestration());
        assertEquals(BatchEvent.Category.END, BatchEvent.Category.fromType("x.job.end"));
        assertEquals(BatchEvent.Category.FAILED, BatchEvent.Category.fromType("x.job.error"));
    }

    @Test
    void rejectsMalformedMessages() {
        assertThrows(IllegalArgumentException.class, () -> parser.parse("1", Map.of(), "not json"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("1", Map.of(), "[]"));
        assertThrows(IllegalArgumentException.class, () -> parser.parse("1", Map.of(), "{\"type\":\"x.start\"}"));
    }
}
