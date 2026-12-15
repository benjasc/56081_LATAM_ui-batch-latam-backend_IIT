package com.equifax.ic.ui.batch.latam.backend.controller;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcessDetail;
import com.equifax.ic.ui.batch.latam.backend.repository.BatchProcessDetailRepository;
import com.equifax.ic.ui.batch.latam.backend.service.BatchProcessService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.dao.IncorrectResultSizeDataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.jpa.open-in-view=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ExtendWith(OutputCaptureExtension.class)
class BatchProcessControllerTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private BatchProcessService service;
    @MockitoBean
    private JwtDecoder jwtDecoder;
    @MockitoSpyBean
    private BatchProcessDetailRepository processDetails;

    @BeforeEach
    void setUp() {
        jdbc.update("delete from batch_process_detail");
        jdbc.update("delete from batch_process");
        jdbc.update("delete from batch_user_detail");
        jdbc.update("delete from batch_user");
        jdbc.update("delete from batch_organization");
        jdbc.update("delete from batch_orchestration");
        jdbc.update("delete from batch_status");
        jdbc.update("insert into batch_status (status_code, status_name) values ('001', 'pendiente')");
        when(jwtDecoder.decode("valid")).thenReturn(jwt("valid", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                "user-1", List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("admin")).thenReturn(jwt("admin",
                List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER", "EFX_IC_ROLE_LATAM_UI_BATCH_ADMIN"),
                "admin-1", List.of("EFX_IC_ORG_ARICALAU")));
    }

    @Test
    void searchesJsonCreationDatesAsFullUtcDaysIncludingFractionalSeconds() throws Exception {
        Long firstId = createDatedProcess("ARICALAU", "first", "user-1", "start.csv", "2026-11-01T00:00:00Z");
        Long lastId = createDatedProcess("ARICALAU", "first", "user-1", "end.csv", "2026-11-30T23:59:59.999999Z");
        createDatedProcess("ARICALAU", "first", "user-1", "before.csv", "2026-10-31T23:59:59.999999Z");
        createDatedProcess("ARICALAU", "first", "user-1", "after.csv", "2026-12-01T00:00:00Z");
        createDatedProcess("ARICALAU", "first", "user-1", "missing-creation.csv", null);
        Long otherId = createDatedProcess("ARICALAU", "first", "other-user", "other.csv", "2026-11-15T12:00:00Z");
        createDatedProcess("OTHER", "first", "user-1", "wrong-organization.csv", "2026-11-15T12:00:00Z");
        createDatedProcess("ARICALAU", "second", "user-1", "wrong-orchestration.csv", "2026-11-15T12:00:00Z");

        mockMvc.perform(jsonSearchRequest("valid", " aricalau ", " FIRST ",
                        "{\"startDate\":\"01/11/2026\",\"endDate\":\"30/11/2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(lastId))
                .andExpect(jsonPath("$[1].id").value(firstId));
        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first",
                        "{\"startDate\":\"01/11/2026\",\"endDate\":\"30/11/2026\",\"allUsers\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(otherId));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first",
                        "{\"startDate\":\"30/11/2026\",\"endDate\":\"30/11/2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(lastId));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"startDate\":\"01/11/2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"endDate\":\"30/11/2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first", "{\"allUsers\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));
        assertEquals(8, count("batch_process"));
        assertEquals(8, count("batch_process_detail"));
    }

    @Test
    void validatesJsonSearchDatesAndBody(CapturedOutput output) throws Exception {
        for (String invalid : List.of("31/11/2026", "29/02/2026", "01/11/2026 00:00:00", "2026-11-01", "")) {
            mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"startDate\":\"" + invalid + "\"}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("startDate must be a valid UTC date in dd/MM/yyyy format"));
        }
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first",
                        "{\"startDate\":\"02/11/2026\",\"endDate\":\"01/11/2026\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("startDate must not be after endDate"));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"endDate\":\"invalid\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("endDate must be a valid UTC date in dd/MM/yyyy format"));
        for (String invalidBody : List.of("{", "[]", "null", "", "{\"startDate\":123}",
                "{\"allUsers\":\"true\"}", "{\"allUsers\":1}")) {
            mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", invalidBody))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("A JSON object is required with optional startDate and endDate "
                            + "strings in dd/MM/yyyy format, allUsers as a boolean, and userId and timeZone as strings"));
        }
        assertTrue(output.getOut().contains("startDate must not be after endDate"));
        assertTrue(output.getOut().contains("Batch process request rejected: invalid or missing JSON body"));
        assertEquals(0, count("batch_process"));
    }

    @Test
    void jsonSearchRetainsAuthorizationChecksAndAcceptsLeapDays() throws Exception {
        when(jwtDecoder.decode("no-user")).thenReturn(jwt("no-user", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                null, List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("wrong-role")).thenReturn(jwt("wrong-role", "OTHER_ROLE",
                "user-1", List.of("EFX_IC_ORG_ARICALAU")));
        mockMvc.perform(jsonSearchRequest(null, "ARICALAU", "first", "{}")).andExpect(status().isUnauthorized());
        mockMvc.perform(jsonSearchRequest("no-user", "ARICALAU", "first", "{\"allUsers\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(jsonSearchRequest("wrong-role", "ARICALAU", "first", "{\"allUsers\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(jsonSearchRequest("valid", "OTHER", "first", "{\"allUsers\":true}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/batch-processes/search").header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                        .header("Organization", "ARICALAU").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Orchestration' is missing"));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first",
                        "{\"startDate\":\"29/02/2028\",\"endDate\":\"29/02/2028\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder jsonSearchRequest(
            String token, String organization, String orchestration, String body) {
        var request = post("/api/batch-processes/search").header("Organization", organization)
                .header("Orchestration", orchestration).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request;
    }

    @Test
    void searchesCreationDateWithInclusiveBoundsAndUserScope() throws Exception {
        Long startId = createDatedProcess("ARICALAU", "first", "user-1", "start.csv", "2026-11-01T00:00:00Z");
        Long endId = createDatedProcess("ARICALAU", "first", "user-1", "end.csv", "2026-11-30T23:59:59Z");
        createDatedProcess("ARICALAU", "first", "user-1", "early.csv", "2026-10-31T23:59:59.999999Z");
        createDatedProcess("ARICALAU", "first", "user-1", "late.csv", "2026-11-30T23:59:59.000001Z");
        createDatedProcess("ARICALAU", "first", "user-1", "missing-creation.csv", null);
        Long otherId = createDatedProcess("ARICALAU", "first", "other-user", "other.csv", "2026-11-15T12:00:00Z");
        createDatedProcess("OTHER", "first", "user-1", "wrong-organization.csv", "2026-11-15T12:00:00Z");
        createDatedProcess("ARICALAU", "second", "user-1", "wrong-orchestration.csv", "2026-11-15T12:00:00Z");

        mockMvc.perform(searchRequest("valid", " aricalau ", " FIRST ")
                        .param("startDate", "01/11/2026 00:00:00")
                        .param("endDate", "30/11/2026 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(endId))
                .andExpect(jsonPath("$[1].id").value(startId));
        mockMvc.perform(searchRequest("admin", "ARICALAU", "first")
                        .param("allUsers", "true").param("startDate", "01/11/2026 00:00:00")
                        .param("endDate", "30/11/2026 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(otherId))
                .andExpect(jsonPath("$[1].id").value(endId))
                .andExpect(jsonPath("$[2].id").value(startId));
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first")
                        .param("startDate", "01/11/2026 00:00:00").param("endDate", "01/11/2026 00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(startId));

        mockMvc.perform(searchRequest("valid", "ARICALAU", "first")
                        .param("startDate", "01/11/2026 00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first")
                        .param("endDate", "30/11/2026 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
        mockMvc.perform(searchRequest("admin", "ARICALAU", "first").param("allUsers", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));
        assertEquals(8, count("batch_process"));
        assertEquals(8, count("batch_process_detail"));
    }

    @Test
    void searchesByCreationDateRegardlessOfProcessingDate() throws Exception {
        Long pendingId = service.create("ARICALAU", "first", "user-1", "Name", false, "pending.csv", unique(), 1).getId();
        jdbc.update("update batch_process set created_at = ? where id = ?",
                Timestamp.from(Instant.parse("2026-11-15T12:00:00Z")), pendingId);
        Long outsideId = createDatedProcess("ARICALAU", "first", "user-1", "outside.csv", "2026-10-31T12:00:00Z");
        jdbc.update("update batch_process set process_date = ? where id = ?",
                Timestamp.from(Instant.parse("2026-11-15T12:00:00Z")), outsideId);

        mockMvc.perform(searchRequest("valid", "ARICALAU", "first")
                        .param("startDate", "01/11/2026 00:00:00")
                        .param("endDate", "30/11/2026 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(pendingId));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first",
                        "{\"startDate\":\"01/11/2026\",\"endDate\":\"30/11/2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(pendingId));
    }

    @Test
    void searchReturnsEmptyResultsWithoutCreatingRecords() throws Exception {
        mockMvc.perform(searchRequest("admin", "ARICALAU", "first")
                        .param("allUsers", "true").param("startDate", "01/11/2026 00:00:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertEquals(0, count("batch_process"));
        assertEquals(0, count("batch_user"));
        assertEquals(0, count("batch_organization"));
    }

    @Test
    void rejectsInvalidSearchDatesAndScope(CapturedOutput output) throws Exception {
        for (String invalid : List.of("31/11/2026 00:00:00", "29/02/2026 00:00:00",
                "01/11/2026 24:00:00", "2026-11-01T00:00:00Z", "01/11/2026", " ")) {
            mockMvc.perform(searchRequest("valid", "ARICALAU", "first").param("startDate", invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value(
                            "startDate must be a valid UTC date in dd/MM/yyyy HH:mm:ss format"));
        }
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first").param("endDate", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "endDate must be a valid UTC date in dd/MM/yyyy HH:mm:ss format"));
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first")
                        .param("startDate", "20/11/2026 00:00:00").param("endDate", "19/11/2026 00:00:00"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("startDate must not be after endDate"));
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first").param("allUsers", "invalid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("allUsers must be true or false"));
        assertTrue(output.getOut().contains("startDate must not be after endDate"));
    }

    @Test
    void searchStillRequiresAuthorizedOrganizationAndUserIdentityForAllUsers() throws Exception {
        when(jwtDecoder.decode("no-user")).thenReturn(jwt("no-user", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                null, List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("wrong-role")).thenReturn(jwt("wrong-role", "OTHER_ROLE",
                "user-1", List.of("EFX_IC_ORG_ARICALAU")));
        mockMvc.perform(searchRequest(null, "ARICALAU", "first").param("allUsers", "true"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(searchRequest("no-user", "ARICALAU", "first").param("allUsers", "true"))
                .andExpect(status().isForbidden());
        mockMvc.perform(searchRequest("wrong-role", "ARICALAU", "first").param("allUsers", "true"))
                .andExpect(status().isForbidden());
        mockMvc.perform(searchRequest("valid", "OTHER", "first").param("allUsers", "true"))
                .andExpect(status().isForbidden());
        mockMvc.perform(searchRequest("valid", "ARICALAU", " ").param("allUsers", "true"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/batch-processes/search").header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                        .header("Organization", "ARICALAU"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Orchestration' is missing"));
    }

    private Long createDatedProcess(String organization, String orchestration, String userId,
                                    String fileName, String createdAt) {
        Long id = service.create(organization, orchestration, userId, "Name", false, fileName, unique(), 1).getId();
        jdbc.update("update batch_process set process_date = ?, created_at = ? where id = ?",
                Timestamp.from(Instant.parse("2020-01-01T00:00:00Z")),
                createdAt == null ? null : Timestamp.from(Instant.parse(createdAt)), id);
        return id;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder searchRequest(
            String token, String organization, String orchestration) {
        var request = get("/api/batch-processes/search").header("Organization", organization)
                .header("Orchestration", orchestration);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request;
    }

    @Test
    void listsOnlyProcessesMatchingAllThreeFilters() throws Exception {
        Long firstId = service.create("ARICALAU", "first", "user-1", "Name", false, "first.csv", unique(), 10).getId();
        Long secondId = service.create("ARICALAU", "first", "user-1", "Name", false, "second.csv", unique(), 20).getId();
        service.create("ARICALAU", "first", "other-user", "Other", false, "other-user.csv", unique(), 30);
        service.create("ARICALAU", "first", "USER-1", "Other", false, "different-user-case.csv", unique(), 30);
        service.create("OTHER", "first", "user-1", "Name", false, "other-organization.csv", unique(), 40);
        service.create("ARICALAU", "second", "user-1", "Name", false, "other-orchestration.csv", unique(), 50);
        Timestamp createdAt = Timestamp.from(Instant.parse("2026-11-19T15:00:00Z"));
        jdbc.update("""
                update batch_process set created_at = ?, process_date = ?, process_end_date = ?,
                    file_process = 'processed.csv', unique_file_name = 'process-unique.csv',
                    has_errors = true, error_filename = 'errors.csv',
                    has_success = true, success_filename = 'success.csv' where id = ?
                """, createdAt, createdAt, createdAt, secondId);
        Timestamp lastAccess = jdbc.queryForObject(
                "select last_access from batch_user where user_id = 'user-1'", Timestamp.class);

        mockMvc.perform(listRequest("valid", " aricalau ", " FIRST "))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(secondId))
                .andExpect(jsonPath("$[1].id").value(firstId))
                .andExpect(jsonPath("$[0].fileName").value("second.csv"))
                .andExpect(jsonPath("$[0].recordsQuantity").value(20))
                .andExpect(jsonPath("$[0].statusCode").value("001"))
                .andExpect(jsonPath("$[0].status").value("pendiente"))
                .andExpect(jsonPath("$[0].organization").value("ARICALAU"))
                .andExpect(jsonPath("$[0].orchestration").value("first"))
                .andExpect(jsonPath("$[0].createdAt").value("2026-11-19T15:00:00Z"))
                .andExpect(jsonPath("$[0].processDate").value("2026-11-19T15:00:00Z"))
                .andExpect(jsonPath("$[0].processEndDate").value("2026-11-19T15:00:00Z"))
                .andExpect(jsonPath("$[0].fileProcess").value("processed.csv"))
                .andExpect(jsonPath("$[0].uniqueFileName").value("process-unique.csv"))
                .andExpect(jsonPath("$[0].hasErrors").value(true))
                .andExpect(jsonPath("$[0].errorFilename").value("errors.csv"))
                .andExpect(jsonPath("$[0].hasSuccess").value(true))
                .andExpect(jsonPath("$[0].successFilename").value("success.csv"))
                .andExpect(jsonPath("$[0].batchUserDetail").doesNotExist())
                .andExpect(jsonPath("$[0].batchOutputResults").doesNotExist());
        assertEquals(lastAccess, jdbc.queryForObject(
                "select last_access from batch_user where user_id = 'user-1'", Timestamp.class));
        assertEquals(6, count("batch_process"));
        assertEquals(6, count("batch_process_detail"));
    }

    @Test
    void returnsEmptyListWithoutCreatingMissingRecords() throws Exception {
        mockMvc.perform(listRequest("valid", "ARICALAU", "unknown"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        service.create("ARICALAU", "first", "other-user", "Other", false, "other.csv", unique(), 1);
        mockMvc.perform(listRequest("valid", "ARICALAU", "first"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        assertEquals(1, count("batch_user"));
        assertEquals(1, count("batch_organization"));
        assertEquals(1, count("batch_orchestration"));
        assertEquals(1, count("batch_process"));
    }

    @Test
    void validatesListingHeadersAndTokenIdentity() throws Exception {
        when(jwtDecoder.decode("no-user")).thenReturn(jwt("no-user", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                null, List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("no-orgs")).thenReturn(jwt("no-orgs", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                "user-1", null));
        when(jwtDecoder.decode("wrong-role")).thenReturn(jwt("wrong-role", "OTHER_ROLE",
                "user-1", List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("invalid-user")).thenReturn(Jwt.withTokenValue("invalid-user").header("alg", "RS256")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER"))
                .claim("organizations", List.of("EFX_IC_ORG_ARICALAU")).claim("UserId", 42).build());
        mockMvc.perform(listRequest(null, "ARICALAU", "first")).andExpect(status().isUnauthorized());
        mockMvc.perform(listRequest("wrong-role", "ARICALAU", "first")).andExpect(status().isForbidden());
        mockMvc.perform(listRequest("no-user", "ARICALAU", "first")).andExpect(status().isForbidden());
        mockMvc.perform(listRequest("invalid-user", "ARICALAU", "first")).andExpect(status().isForbidden());
        mockMvc.perform(listRequest("no-orgs", "ARICALAU", "first")).andExpect(status().isForbidden());
        mockMvc.perform(listRequest("valid", "OTHER", "first")).andExpect(status().isForbidden());
        mockMvc.perform(listRequest("valid", " ", "first")).andExpect(status().isBadRequest());
        mockMvc.perform(listRequest("valid", "ARICALAU", " ")).andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/listall").header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                        .header("Organization", "ARICALAU"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Orchestration' is missing"));
        mockMvc.perform(get("/api/listall").header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                        .header("Orchestration", "first"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Organization' is missing"));
    }

    @Test
    void acceptsLowercaseFilename() throws Exception {
        mockMvc.perform(request("valid", "ARICALAU", "first",
                        "{\"uniqueFileName\":\"" + unique() + "\",\"filename\":\"new_file.csv\",\"recordsQuantity\":3333}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.fileName").value("new_file.csv"))
                .andExpect(jsonPath("$.recordsQuantity").value(3333));
        assertEquals("new_file.csv", jdbc.queryForObject("select file_name from batch_process", String.class));
    }

    @Test
    void validatesUniqueFileName() throws Exception {
        String body = "{\"uniqueFileName\":\"BATH_input20261208161837000.csv\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}";
        mockMvc.perform(request("valid", "ARICALAU", "first", body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uniqueFileName").value("BATH_input20261208161837000.csv"));
        mockMvc.perform(request("valid", "ARICALAU", "first", body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("uniqueFileName is already registered"));
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"fileName\":\"input.csv\",\"recordsQuantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("uniqueFileName must contain between 1 and 255 characters"));
        mockMvc.perform(request("valid", "ARICALAU", "first",
                        "{\"uniqueFileName\":\"../x.csv\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("uniqueFileName must not contain path separators"));
        assertEquals(1, count("batch_process"));
        assertEquals("BATH_input20261208161837000.csv",
                jdbc.queryForObject("select unique_file_name from batch_process", String.class));
    }

    @Test
    void reportsAndLogsValidationFailures(CapturedOutput output) throws Exception {
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"recordsQuantity\":3333}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("fileName must contain between 1 and 255 characters"));
        assertTrue(output.getOut().contains("Batch process request failed with status 400"));

        mockMvc.perform(request("valid", "ARICALAU", "first", "{"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("A JSON body is required with fileName (or filename) and uniqueFileName as strings and "
                        + "recordsQuantity as a non-negative integer within the 32-bit integer range"));
        assertTrue(output.getOut().contains("Batch process request rejected: invalid or missing JSON body"));

        mockMvc.perform(post("/api/batch-processes").header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                        .header("Organization", "ARICALAU").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Orchestration' is missing"));
        assertTrue(output.getOut().contains("Required header 'Orchestration' is missing"));
        assertEquals(0, count("batch_process"));
    }

    @Test
    void createsProcessesAndReusesRelatedRecordsIgnoringNameCase() throws Exception {
        mockMvc.perform(request("valid", "ARICALAU", "ualaclick01", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":5}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fileName").value("input.csv"))
                .andExpect(jsonPath("$.recordsQuantity").value(5))
                .andExpect(jsonPath("$.statusCode").value("001"))
                .andExpect(jsonPath("$.status").value("pendiente"));
        mockMvc.perform(request("valid", "aricalau", "UALACLICK01", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"second.csv\",\"recordsQuantity\":0}"))
                .andExpect(status().isCreated());

        assertEquals(2, count("batch_process"));
        assertEquals(2, count("batch_process_detail"));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from batch_process_detail d
                join batch_process p on p.id = d.batch_process_id
                where d.created_at = p.created_at
                  and d.instance_id is null and d.process_type is null
                  and d.message is null and d.type is null
                """, Integer.class));
        assertEquals(2, jdbc.queryForObject(
                "select count(distinct batch_process_id) from batch_process_detail", Integer.class));
        assertEquals(1, count("batch_organization"));
        assertEquals(1, count("batch_orchestration"));
        assertEquals(1, count("batch_user"));
        assertEquals(1, count("batch_user_detail"));
        assertEquals(2, jdbc.queryForObject("""
                select count(*) from batch_process p
                join batch_status s on s.id = p.batch_status_id
                join batch_user_detail d on d.id = p.batch_user_detail_id
                join batch_user u on u.id = d.batch_user_id
                join batch_organization o on o.id = d.batch_organization_id
                join batch_orchestration r on r.id = d.batch_orchestration_id
                where s.status_code = '001' and u.user_id = 'user-1'
                  and o.organization_name = 'ARICALAU' and r.orchestration_name = 'ualaclick01'
                  and p.created_at is not null
                """, Integer.class));
    }

    @Test
    void createsSeparateUserDetailsForDifferentUsersOrOrchestrations() throws Exception {
        when(jwtDecoder.decode("other")).thenReturn(jwt("other", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                "user-2", List.of("EFX_IC_ORG_ARICALAU")));
        mockMvc.perform(request("valid", "ARICALAU", "first", body())).andExpect(status().isCreated());
        mockMvc.perform(request("other", "ARICALAU", "first", body())).andExpect(status().isCreated());
        mockMvc.perform(request("valid", "ARICALAU", "second", body())).andExpect(status().isCreated());
        assertEquals(3, count("batch_user_detail"));
        assertEquals(2, count("batch_user"));
        assertEquals(2, count("batch_orchestration"));
        assertEquals(1, count("batch_organization"));
    }

    @Test
    void refreshesUserNameAdminAndLastAccessFromTheCurrentToken() throws Exception {
        when(jwtDecoder.decode("admin")).thenReturn(Jwt.withTokenValue("admin").header("alg", "RS256")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER", "EFX_IC_ROLE_BATCH_ADMIN"))
                .claim("organizations", List.of("EFX_IC_ORG_ARICALAU"))
                .claim("UserId", "user-1").claim("name", "First Name").build());
        when(jwtDecoder.decode("updated")).thenReturn(Jwt.withTokenValue("updated").header("alg", "RS256")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER"))
                .claim("organizations", List.of("EFX_IC_ORG_ARICALAU"))
                .claim("UserId", "user-1").claim("name", "Updated Name").build());
        when(jwtDecoder.decode("no-name")).thenReturn(Jwt.withTokenValue("no-name").header("alg", "RS256")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER"))
                .claim("organizations", List.of("EFX_IC_ORG_ARICALAU"))
                .claim("UserId", "user-1").build());

        mockMvc.perform(request("admin", "ARICALAU", "first", body())).andExpect(status().isCreated());
        assertEquals("First Name", jdbc.queryForObject("select user_name from batch_user", String.class));
        assertEquals(Boolean.TRUE, jdbc.queryForObject("select is_admin from batch_user", Boolean.class));
        assertNotNull(jdbc.queryForObject("select last_access from batch_user", Timestamp.class));

        Timestamp oldAccess = Timestamp.from(Instant.parse("2000-01-01T00:00:00Z"));
        jdbc.update("update batch_user set last_access = ?", oldAccess);
        mockMvc.perform(request("updated", "ARICALAU", "first", body())).andExpect(status().isCreated());
        assertEquals("Updated Name", jdbc.queryForObject("select user_name from batch_user", String.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select is_admin from batch_user", Boolean.class));
        assertTrue(jdbc.queryForObject("select last_access from batch_user", Timestamp.class).after(oldAccess));

        mockMvc.perform(request("no-name", "ARICALAU", "first", body())).andExpect(status().isCreated());
        assertEquals("Updated Name", jdbc.queryForObject("select user_name from batch_user", String.class));
        assertEquals(1, count("batch_user"));
        assertEquals(1, count("batch_user_detail"));
        assertEquals(3, count("batch_process"));
    }

    @Test
    void rejectsUnauthorizedOrganizationsAndMissingIdentity() throws Exception {
        when(jwtDecoder.decode("no-user")).thenReturn(jwt("no-user", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                null, List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("no-orgs")).thenReturn(jwt("no-orgs", "EFX_IC_ROLE_LATAM_UI_BATCH_USER",
                "user-1", null));
        when(jwtDecoder.decode("wrong-role")).thenReturn(jwt("wrong-role", "OTHER_ROLE",
                "user-1", List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("invalid-user")).thenReturn(Jwt.withTokenValue("invalid-user").header("alg", "RS256")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER"))
                .claim("organizations", List.of("EFX_IC_ORG_ARICALAU")).claim("UserId", 42).build());
        when(jwtDecoder.decode("oversized-name")).thenReturn(Jwt.withTokenValue("oversized-name").header("alg", "RS256")
                .claim("roles", List.of("EFX_IC_ROLE_LATAM_UI_BATCH_USER"))
                .claim("organizations", List.of("EFX_IC_ORG_ARICALAU"))
                .claim("UserId", "user-1").claim("name", "a".repeat(256)).build());
        String body = "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}";
        mockMvc.perform(request(null, "ARICALAU", "first", body)).andExpect(status().isUnauthorized());
        mockMvc.perform(request("wrong-role", "ARICALAU", "first", body)).andExpect(status().isForbidden());
        mockMvc.perform(request("valid", "OTHER", "first", body)).andExpect(status().isForbidden());
        mockMvc.perform(request("no-user", "ARICALAU", "first", body)).andExpect(status().isForbidden());
        mockMvc.perform(request("no-orgs", "ARICALAU", "first", body)).andExpect(status().isForbidden());
        mockMvc.perform(request("invalid-user", "ARICALAU", "first", body)).andExpect(status().isForbidden());
        mockMvc.perform(request("oversized-name", "ARICALAU", "first", body)).andExpect(status().isForbidden());
        assertEquals(0, count("batch_process"));
        assertEquals(0, count("batch_user"));
    }

    @Test
    void rejectsInvalidInput() throws Exception {
        String validBody = "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}";
        mockMvc.perform(request("valid", " ", "first", validBody)).andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", " ", validBody)).andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\" \",\"recordsQuantity\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":123,\"recordsQuantity\":1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":-1}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":1.5}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":\"1\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":2147483648}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/batch-processes").header(HttpHeaders.AUTHORIZATION, "Bearer valid")
                        .header("Organization", "ARICALAU").contentType(MediaType.APPLICATION_JSON).content(validBody))
                .andExpect(status().isBadRequest());
        assertEquals(0, count("batch_process"));
    }

    @Test
    void missingPendingStatusDoesNotCreateRecords() throws Exception {
        jdbc.update("delete from batch_status");
        mockMvc.perform(request("valid", "ARICALAU", "first", "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}"))
                .andExpect(status().isInternalServerError());
        assertEquals(0, count("batch_process"));
        assertEquals(0, count("batch_organization"));
        assertEquals(0, count("batch_orchestration"));
        assertEquals(0, count("batch_user"));
    }

    @Test
    void rollsBackNewOrganizationIfExistingOrchestrationIsAmbiguous() {
        jdbc.update("insert into batch_orchestration (orchestration_name) values ('first'), ('FIRST')");
        assertThrows(IncorrectResultSizeDataAccessException.class,
                () -> service.create("ARICALAU", "first", "user-1", "Name", false, "input.csv", unique(), 1));
        assertEquals(0, count("batch_organization"));
        assertEquals(0, count("batch_process"));
        assertEquals(0, count("batch_user"));
    }

    @Test
    void rollsBackUserUpdatesIfProcessInsertionFails() {
        jdbc.update("insert into batch_user (user_id, user_name, is_admin, last_access) values (?, ?, ?, ?)",
                "user-1", "Original Name", false, Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.create("ARICALAU", "first", "user-1", "New Name", true, "a".repeat(256), unique(), 1));
        assertEquals("Original Name", jdbc.queryForObject("select user_name from batch_user", String.class));
        assertEquals(Boolean.FALSE, jdbc.queryForObject("select is_admin from batch_user", Boolean.class));
        assertEquals(Timestamp.from(Instant.parse("2000-01-01T00:00:00Z")),
                jdbc.queryForObject("select last_access from batch_user", Timestamp.class));
        assertEquals(0, count("batch_process"));
        assertEquals(0, count("batch_process_detail"));
        assertEquals(0, count("batch_organization"));
    }

    @Test
    void rollsBackProcessAndRelatedRecordsIfDetailInsertionFails() {
        doThrow(new DataIntegrityViolationException("Detail insertion failed"))
                .when(processDetails).save(any(BatchProcessDetail.class));
        assertThrows(DataIntegrityViolationException.class,
                () -> service.create("ARICALAU", "first", "user-1", "Name", false, "input.csv", unique(), 1));
        assertEquals(0, count("batch_process"));
        assertEquals(0, count("batch_process_detail"));
        assertEquals(0, count("batch_user_detail"));
        assertEquals(0, count("batch_user"));
        assertEquals(0, count("batch_organization"));
        assertEquals(0, count("batch_orchestration"));
    }

    @Test
    void concurrentRequestsReuseRelatedRecords() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Long> first = executor.submit(() -> {
                start.await();
                return service.create("ARICALAU", "first", "user-1", "Name", false, "a.csv", unique(), 1).getId();
            });
            Future<Long> second = executor.submit(() -> {
                start.await();
                return service.create("ARICALAU", "first", "user-1", "Name", false, "b.csv", unique(), 1).getId();
            });
            start.countDown();
            assertNotEquals(first.get(30, TimeUnit.SECONDS), second.get(30, TimeUnit.SECONDS));
            assertEquals(2, count("batch_process"));
            assertEquals(2, count("batch_process_detail"));
            assertEquals(2, jdbc.queryForObject(
                    "select count(distinct batch_process_id) from batch_process_detail", Integer.class));
            assertEquals(1, count("batch_organization"));
            assertEquals(1, count("batch_orchestration"));
            assertEquals(1, count("batch_user"));
            assertEquals(1, count("batch_user_detail"));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void onlyAdminsCanSearchOtherUsersProcesses() throws Exception {
        createDatedProcess("ARICALAU", "first", "user-1", "mine.csv", "2026-11-10T12:00:00Z");
        createDatedProcess("ARICALAU", "first", "other-user", "other.csv", "2026-11-10T12:00:00Z");

        // Usuario sin rol admin: todos los usuarios u otro usuario -> 403 (POST y GET)
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"allUsers\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Only LATAM_UI_BATCH_ADMIN users can search other users' processes"));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"userId\":\"other-user\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(searchRequest("valid", "ARICALAU", "first").param("allUsers", "true"))
                .andExpect(status().isForbidden());
        // Usuario sin rol admin pidiendo su propio userId -> permitido
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"userId\":\"user-1\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("mine.csv"));
    }

    @Test
    void adminSearchesAllUsersOwnProcessesOrASpecificUser() throws Exception {
        Long ownId = createDatedProcess("ARICALAU", "first", "admin-1", "own.csv", "2026-11-10T12:00:00Z");
        Long userId = createDatedProcess("ARICALAU", "first", "user-1", "user.csv", "2026-11-11T12:00:00Z");
        Long otherId = createDatedProcess("ARICALAU", "first", "other-user", "other.csv", "2026-11-12T12:00:00Z");

        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first", "{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(ownId));
        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first", "{\"allUsers\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].id").value(otherId))
                .andExpect(jsonPath("$[0].userId").value("other-user"))
                .andExpect(jsonPath("$[0].userName").value("Name"));
        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first", "{\"userId\":\" user-1 \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(userId))
                .andExpect(jsonPath("$[0].userId").value("user-1"));
        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first", "{\"allUsers\":true,\"userId\":\"user-1\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("allUsers and userId cannot be combined"));
        mockMvc.perform(jsonSearchRequest("admin", "ARICALAU", "first", "{\"userId\":\"nobody\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void jsonSearchUsesFullDaysInTheRequestedTimeZone() throws Exception {
        // 30/11 22:00 en Santiago (UTC-3) = 01/12 01:00 UTC
        Long lateLocalId = createDatedProcess("ARICALAU", "first", "user-1", "late.csv", "2026-12-01T01:00:00Z");
        // 01/11 00:30 UTC = 31/10 21:30 en Santiago: fuera del rango local
        createDatedProcess("ARICALAU", "first", "user-1", "early.csv", "2026-11-01T00:30:00Z");

        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first",
                        "{\"startDate\":\"01/11/2026\",\"endDate\":\"30/11/2026\",\"timeZone\":\"America/Santiago\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(lateLocalId));
        // Sin timeZone se mantiene el comportamiento anterior (días UTC)
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first",
                        "{\"startDate\":\"01/11/2026\",\"endDate\":\"30/11/2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].fileName").value("early.csv"));
        mockMvc.perform(jsonSearchRequest("valid", "ARICALAU", "first", "{\"timeZone\":\"Mars/Base\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(
                        "timeZone must be a valid IANA time zone, for example America/Santiago"));
    }

    @Test
    void listsUsersWithProcessesOnlyForAdmins() throws Exception {
        service.create("ARICALAU", "first", "user-b", "Beatriz", false, "b.csv", unique(), 1);
        service.create("ARICALAU", "first", "user-a", "andrés", false, "a1.csv", unique(), 1);
        service.create("ARICALAU", "first", "user-a", "andrés", false, "a2.csv", unique(), 1);
        service.create("ARICALAU", "second", "user-c", "Carla", false, "c.csv", unique(), 1);
        service.create("OTHER", "first", "user-d", "Diego", false, "d.csv", unique(), 1);

        mockMvc.perform(usersRequest("admin", " aricalau ", "FIRST"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].userId").value("user-a"))
                .andExpect(jsonPath("$[0].name").value("andrés"))
                .andExpect(jsonPath("$[1].userId").value("user-b"));
        mockMvc.perform(usersRequest("valid", "ARICALAU", "first"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.detail").value("Only LATAM_UI_BATCH_ADMIN users can list users"));
        mockMvc.perform(usersRequest("admin", "OTHER", "first"))
                .andExpect(status().isForbidden());
        mockMvc.perform(usersRequest(null, "ARICALAU", "first"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/batch-processes/users").header(HttpHeaders.AUTHORIZATION, "Bearer admin")
                        .header("Organization", "ARICALAU"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Required header 'Orchestration' is missing"));
    }

    @Test
    void requiresABatchRole() throws Exception {
        when(jwtDecoder.decode("ic-only")).thenReturn(jwt("ic-only", "EFX_IC_ROLE_LATAM_UI_IC_USER",
                "user-1", List.of("EFX_IC_ORG_ARICALAU")));
        when(jwtDecoder.decode("admin-only")).thenReturn(jwt("admin-only", "EFX_IC_ROLE_LATAM_UI_BATCH_ADMIN",
                "admin-1", List.of("EFX_IC_ORG_ARICALAU")));

        mockMvc.perform(listRequest("ic-only", "ARICALAU", "first")).andExpect(status().isForbidden());
        mockMvc.perform(listRequest("valid", "ARICALAU", "first")).andExpect(status().isOk());
        mockMvc.perform(listRequest("admin-only", "ARICALAU", "first")).andExpect(status().isOk());
    }

    @Test
    void listIncludesTheProcessOwner() throws Exception {
        service.create("ARICALAU", "first", "user-1", "Name", false, "owned.csv", unique(), 1);
        mockMvc.perform(listRequest("valid", "ARICALAU", "first"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].userId").value("user-1"))
                .andExpect(jsonPath("$[0].userName").value("Name"));
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder usersRequest(
            String token, String organization, String orchestration) {
        var request = get("/api/batch-processes/users").header("Organization", organization)
                .header("Orchestration", orchestration);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request;
    }

    private static final java.util.concurrent.atomic.AtomicLong UNIQUE = new java.util.concurrent.atomic.AtomicLong();

    private static String unique() {
        return "unique-" + UNIQUE.incrementAndGet() + ".csv";
    }

    private static String body() {
        return "{\"uniqueFileName\":\"" + unique() + "\",\"fileName\":\"input.csv\",\"recordsQuantity\":1}";
    }

    private int count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Integer.class);
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder listRequest(
            String token, String organization, String orchestration) {
        var request = get("/api/listall").header("Organization", organization)
                .header("Orchestration", orchestration);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request;
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request(
            String token, String organization, String orchestration, String body) {
        var request = post("/api/batch-processes").header("Organization", organization)
                .header("Orchestration", orchestration).contentType(MediaType.APPLICATION_JSON).content(body);
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return request;
    }

    private static Jwt jwt(String token, String role, String userId, List<String> organizations) {
        return jwt(token, List.of(role), userId, organizations);
    }

    private static Jwt jwt(String token, List<String> roles, String userId, List<String> organizations) {
        var builder = Jwt.withTokenValue(token).header("alg", "RS256").claim("roles", roles).claim("name", "Name");
        if (userId != null) {
            builder.claim("UserId", userId);
        }
        if (organizations != null) {
            builder.claim("organizations", organizations);
        }
        return builder.build();
    }
}
