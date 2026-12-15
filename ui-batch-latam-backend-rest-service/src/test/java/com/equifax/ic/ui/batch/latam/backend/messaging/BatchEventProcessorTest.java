package com.equifax.ic.ui.batch.latam.backend.messaging;

import com.equifax.ic.ui.batch.latam.backend.messaging.BatchEventProcessor.Outcome;
import com.equifax.ic.ui.batch.latam.backend.service.BatchProcessExpirationJob;
import com.equifax.ic.ui.batch.latam.backend.service.BatchProcessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.jpa.open-in-view=false")
@ActiveProfiles("test")
class BatchEventProcessorTest {
    private static final String BUCKET = "ca-gbp-latam-parag-input-beta";
    private static final String IV_ID = "20261208211938637673891-7dzfe";
    private static final String BP_ID = "20261208212550839214219-jog9t";
    private static final String IV_PREFIX =
            "softbackup/internal/ecicprodubanco/produbanco-iv/execution/" + IV_ID + "/inbound/";
    private static final String BP_PREFIX =
            "softbackup/internal/ecicprodubanco/produbanco/execution/" + BP_ID + "/inbound/";
    private static final String UNIQUE_NAME = "BATHICLAT62161UAT_ecicprodubanco-produbanco-iv20261208161837000.csv";

    @Autowired
    private BatchEventProcessor processor;
    @Autowired
    private BatchEventParser parser;
    @Autowired
    private BatchProcessService service;
    @Autowired
    private BatchProcessExpirationJob expirationJob;
    @Autowired
    private JdbcTemplate jdbc;
    @MockitoBean
    private ExecutionFileLocator fileLocator;
    @MockitoBean
    private JwtDecoder jwtDecoder;

    private Long processId;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from batch_process_detail");
        jdbc.update("delete from batch_process");
        jdbc.update("delete from batch_user_detail");
        jdbc.update("delete from batch_user");
        jdbc.update("delete from batch_organization");
        jdbc.update("delete from batch_orchestration");
        jdbc.update("delete from batch_status");
        jdbc.update("""
                insert into batch_status (status_code, status_name) values
                ('001', 'pendiente'), ('002', 'validacion'), ('003', 'ejecucion'),
                ('004', 'finalizado'), ('005', 'cancelado'), ('006', 'expirado')
                """);
        processId = service.create("ecicprodubanco", "produbanco", "user-1", "Name", false, "input.csv",
                UNIQUE_NAME, 10).getId();
        when(fileLocator.inboundFileNames(BUCKET, IV_PREFIX)).thenReturn(List.of(UNIQUE_NAME + ".rle"));
        when(fileLocator.inboundFileNames(BUCKET, BP_PREFIX))
                .thenReturn(List.of("BATHICLAT62161UAT_ecicprodubanco-produbanco" + IV_ID + ".rle"));
    }

    @Test
    void followsTheRealEventSequenceUntilFinished() {
        assertEquals(Outcome.APPLIED, processor.process(ivStart()));
        assertEquals("002", status());
        assertEquals(IV_ID, column("input_validation_instance_id"));

        assertEquals(Outcome.APPLIED, processor.process(bpStart()));
        assertEquals("003", status());
        assertEquals(BP_ID, column("batch_instance_id"));
        assertEquals(Instant.parse("2026-12-08T21:25:55.560Z"),
                jdbc.queryForObject("select process_date from batch_process", Timestamp.class).toInstant()
                        .truncatedTo(java.time.temporal.ChronoUnit.MILLIS));

        // END of inputValidation arrives after batchProcess started; it must not move the status back.
        assertEquals(Outcome.RECORDED, processor.process(ivEnd()));
        assertEquals(Outcome.RECORDED, processor.process(metrics("m1", IV_ID, "produbanco-iv", "inputValidation")));
        assertEquals("003", status());

        assertEquals(Outcome.APPLIED, processor.process(bpEnd()));
        assertEquals(Outcome.RECORDED, processor.process(metrics("m2", BP_ID, "produbanco", "batchProcess")));
        assertEquals("004", status());
        assertEquals(Instant.parse("2026-12-08T21:35:42.017Z"),
                jdbc.queryForObject("select process_end_date from batch_process", Timestamp.class).toInstant()
                        .truncatedTo(java.time.temporal.ChronoUnit.MILLIS));

        // The bucket is read only once per execution: later events are resolved from the database.
        verify(fileLocator).inboundFileNames(BUCKET, IV_PREFIX);
        verify(fileLocator).inboundFileNames(BUCKET, BP_PREFIX);
        assertEquals(6, jdbc.queryForObject(
                "select count(*) from batch_process_detail where event_id is not null", Integer.class));
    }

    @Test
    void ignoresDuplicatedEvents() {
        assertEquals(Outcome.APPLIED, processor.process(ivStart()));
        assertEquals(Outcome.DUPLICATE, processor.process(ivStart()));
        assertEquals(1, jdbc.queryForObject(
                "select count(*) from batch_process_detail where event_id is not null", Integer.class));
    }

    @Test
    void ignoresEventsOfUnknownExecutions() {
        when(fileLocator.inboundFileNames(BUCKET, IV_PREFIX)).thenReturn(List.of("other-file.csv.rle"));
        assertEquals(Outcome.IGNORED, processor.process(ivStart()));
        assertEquals(Outcome.IGNORED, processor.process(metrics("m1", IV_ID, "produbanco-iv", "inputValidation")));
        assertEquals("001", status());
        assertNull(column("input_validation_instance_id"));
    }

    @Test
    void metricsEventsNeverReadTheBucket() {
        assertEquals(Outcome.IGNORED, processor.process(metrics("m1", IV_ID, "produbanco-iv", "inputValidation")));
        verify(fileLocator, never()).inboundFileNames(anyString(), anyString());
    }

    @Test
    void failedEventCancelsTheProcess() {
        processor.process(ivStart());
        processor.process(bpStart());
        assertEquals(Outcome.APPLIED, processor.process(event("f1", "gbp.core.event.email.job.failed", BP_ID,
                "produbanco", "batchProcess", "2026-12-08T21:30:00")));
        assertEquals("005", status());
        assertEquals(Outcome.RECORDED, processor.process(bpEnd()));
        assertEquals("005", status());
    }

    @Test
    void missingStatusRowFailsSoTheMessageIsRedelivered() {
        jdbc.update("delete from batch_status where status_code = '002'");
        assertThrows(IllegalStateException.class, () -> processor.process(ivStart()));
    }

    @Test
    void expiresProcessesFinishedMoreThanADayAgo() {
        processor.process(ivStart());
        processor.process(bpStart());
        processor.process(bpEnd());
        jdbc.update("update batch_process set status_updated_at = ? where id = ?",
                Timestamp.from(Instant.now().minusSeconds(2 * 24 * 3600)), processId);
        Long recent = service.create("ecicprodubanco", "produbanco", "user-1", "Name", false, "b.csv", "b.csv", 1)
                .getId();
        jdbc.update("""
                update batch_process set status_updated_at = ?,
                batch_status_id = (select id from batch_status where status_code = '004') where id = ?
                """, Timestamp.from(Instant.now()), recent);

        assertEquals(1, expirationJob.expireFinishedProcesses());
        assertEquals("006", status());
        assertEquals("004", jdbc.queryForObject("""
                select s.status_code from batch_process p join batch_status s on s.id = p.batch_status_id
                where p.id = ?""", String.class, recent));
    }

    @Test
    void extractsTheInputValidationInstanceIdFromBatchFileNames() {
        assertEquals(IV_ID, BatchEventProcessor.inputValidationInstanceId(
                "BATHICLAT62161UAT_ecicprodubanco-produbanco" + IV_ID, "ecicprodubanco-produbanco").orElseThrow());
        assertEquals(IV_ID, BatchEventProcessor.inputValidationInstanceId("prefix_" + IV_ID, "missing-marker")
                .orElseThrow());
    }

    private String status() {
        return jdbc.queryForObject("""
                select s.status_code from batch_process p join batch_status s on s.id = p.batch_status_id
                where p.id = ?""", String.class, processId);
    }

    private String column(String name) {
        return jdbc.queryForObject("select " + name + " from batch_process where id = ?", String.class, processId);
    }

    private BatchEvent ivStart() {
        return event("2994278b-8e3b-483a-8a43-7314bc67875d", "gbp.core.event.email.job.start", IV_ID,
                "produbanco-iv", "inputValidation", "2026-12-08T21:19:43.721595991");
    }

    private BatchEvent bpStart() {
        return event("f73af6a3-72d6-492d-b713-3117be7ea827", "gbp.core.event.email.job.start", BP_ID,
                "produbanco", "batchProcess", "2026-12-08T21:25:55.560692303");
    }

    private BatchEvent ivEnd() {
        return event("9e9a7138-085d-4b01-8524-4b5e08fb61e9", "gbp.core.event.email.job.end", IV_ID,
                "produbanco-iv", "inputValidation", "2026-12-08T21:25:56.726847869");
    }

    private BatchEvent bpEnd() {
        return event("da118ca8-10f2-4aa1-a9a3-5258e8be96a1", "gbp.core.event.email.job.end", BP_ID,
                "produbanco", "batchProcess", "2026-12-08T21:35:42.017834219");
    }

    private BatchEvent metrics(String id, String instanceId, String orchestration, String processType) {
        return event(id, "gbp.core.event.system.metrics.ingested", instanceId, orchestration, processType,
                "2026-12-08T21:40:16.680145316");
    }

    private BatchEvent event(String id, String type, String instanceId, String orchestration, String processType,
                             String timeStamp) {
        String payload = """
                {"id":"%s","source":"global.process/airflow","type":"%s","data":{"instanceId":"%s",
                "bu-code":"latam-parag","bu":"latam-parag","metadata":{"dagName":"ecicprodubanco_%s_dag",
                "processType":"%s"},"timeStamp":"%s"}}""".formatted(id, type, instanceId, orchestration,
                processType, timeStamp);
        return parser.parse("msg-" + id, Map.of("buCode", "latam-parag", "type", type), payload);
    }
}
