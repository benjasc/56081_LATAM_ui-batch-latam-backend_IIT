package com.equifax.ic.ui.batch.latam.backend.controller;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import com.equifax.ic.ui.batch.latam.backend.domain.dto.BatchProcessResponse;
import com.equifax.ic.ui.batch.latam.backend.domain.dto.BatchUserResponse;
import com.equifax.ic.ui.batch.latam.backend.security.InfoAuthExtractor;
import com.equifax.ic.ui.batch.latam.backend.service.BatchProcessService;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.time.LocalDate;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Date;
import java.util.List;
import java.util.Locale;

@RestController
@RequestMapping("/api")
public class BatchProcessController {
    private static final Logger LOGGER = LoggerFactory.getLogger(BatchProcessController.class);
    private static final String ORGANIZATION_PREFIX = "EFX_IC_ORG_";
    private static final String ADMIN_ONLY = "Only LATAM_UI_BATCH_ADMIN users can search other users' processes";
    private static final DateTimeFormatter FILTER_DATE_FORMAT = DateTimeFormatter
            .ofPattern("dd/MM/uuuu HH:mm:ss", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private static final DateTimeFormatter FILTER_DAY_FORMAT = DateTimeFormatter
            .ofPattern("dd/MM/uuuu", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT);
    private final BatchProcessService processService;
    private final InfoAuthExtractor infoAuthExtractor;

    public BatchProcessController(BatchProcessService processService, InfoAuthExtractor infoAuthExtractor) {
        this.processService = processService;
        this.infoAuthExtractor = infoAuthExtractor;
    }

    @GetMapping("/listall")
    public List<BatchProcessResponse> list(@RequestHeader("Organization") String organization,
                                           @RequestHeader("Orchestration") String orchestration,
                                           @AuthenticationPrincipal Jwt jwt) {
        String organizationName = requiredValue(organization, "Organization");
        String orchestrationName = requiredValue(orchestration, "Orchestration");
        String userId = requireAuthorizedUser(jwt, organizationName);
        return processService.list(userId, organizationName, orchestrationName);
    }

    @GetMapping("/batch-processes/search")
    public List<BatchProcessResponse> search(@RequestHeader("Organization") String organization,
                                             @RequestHeader("Orchestration") String orchestration,
                                             @RequestParam(defaultValue = "false") String allUsers,
                                             @RequestParam(required = false) String startDate,
                                             @RequestParam(required = false) String endDate,
                                             @AuthenticationPrincipal Jwt jwt) {
        String organizationName = requiredValue(organization, "Organization");
        String orchestrationName = requiredValue(orchestration, "Orchestration");
        String userId = requireAuthorizedUser(jwt, organizationName);
        if (!allUsers.equals("true") && !allUsers.equals("false")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "allUsers must be true or false");
        }
        boolean everyUser = Boolean.parseBoolean(allUsers);
        if (everyUser && !infoAuthExtractor.isAdminToken()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ADMIN_ONLY);
        }
        Date start = parseFilterDate(startDate, "startDate");
        Date end = parseFilterDate(endDate, "endDate");
        if (start != null && end != null && start.after(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }
        return processService.search(everyUser ? null : userId, organizationName, orchestrationName,
                start, end, false);
    }

    @PostMapping("/batch-processes/search")
    public List<BatchProcessResponse> search(@RequestHeader("Organization") String organization,
                                             @RequestHeader("Orchestration") String orchestration,
                                             @RequestBody SearchBatchProcessesRequest request,
                                             @AuthenticationPrincipal Jwt jwt) {
        String organizationName = requiredValue(organization, "Organization");
        String orchestrationName = requiredValue(orchestration, "Orchestration");
        String userId = requireAuthorizedUser(jwt, organizationName);
        String targetUserId = searchTarget(userId, Boolean.TRUE.equals(request.allUsers()), request.userId());
        ZoneId zone = parseTimeZone(request.timeZone());
        LocalDate startDay = parseFilterDay(request.startDate(), "startDate");
        LocalDate endDay = parseFilterDay(request.endDate(), "endDate");
        if (startDay != null && endDay != null && startDay.isAfter(endDay)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "startDate must not be after endDate");
        }
        // Días completos en la zona horaria del usuario (UTC si no se indica).
        Date start = startDay == null ? null : Date.from(startDay.atStartOfDay(zone).toInstant());
        Date endExclusive = endDay == null ? null : Date.from(endDay.plusDays(1).atStartOfDay(zone).toInstant());
        return processService.search(targetUserId, organizationName, orchestrationName, start, endExclusive, true);
    }

    /**
     * Usuarios con procesos en la organización y orquestación (selector "Un usuario" de la búsqueda).
     * Solo para administradores (rol LATAM_UI_BATCH_ADMIN).
     */
    @GetMapping("/batch-processes/users")
    public List<BatchUserResponse> users(@RequestHeader("Organization") String organization,
                                         @RequestHeader("Orchestration") String orchestration,
                                         @AuthenticationPrincipal Jwt jwt) {
        String organizationName = requiredValue(organization, "Organization");
        String orchestrationName = requiredValue(orchestration, "Orchestration");
        requireAuthorizedUser(jwt, organizationName);
        if (!infoAuthExtractor.isAdminToken()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only LATAM_UI_BATCH_ADMIN users can list users");
        }
        return processService.listUsers(organizationName, orchestrationName);
    }

    /**
     * Usuario cuyos procesos se buscan: el propio (por defecto), uno específico (userId) o todos (null).
     * Ver procesos de otros usuarios exige el rol LATAM_UI_BATCH_ADMIN.
     */
    private String searchTarget(String tokenUserId, boolean allUsers, String requestedUserId) {
        String requested = requestedUserId == null || requestedUserId.isBlank() ? null : requestedUserId.strip();
        if (requested != null && requested.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "userId must contain between 1 and 255 characters");
        }
        if (allUsers && requested != null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "allUsers and userId cannot be combined");
        }
        boolean otherUsers = allUsers || (requested != null && !requested.equals(tokenUserId));
        if (otherUsers && !infoAuthExtractor.isAdminToken()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, ADMIN_ONLY);
        }
        return allUsers ? null : requested != null ? requested : tokenUserId;
    }

    private static ZoneId parseTimeZone(String value) {
        if (value == null) {
            return ZoneOffset.UTC;
        }
        try {
            return ZoneId.of(value.strip());
        } catch (DateTimeException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "timeZone must be a valid IANA time zone, for example America/Santiago");
        }
    }

    private static LocalDate parseFilterDay(String value, String parameter) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDate.parse(value, FILTER_DAY_FORMAT);
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    parameter + " must be a valid UTC date in dd/MM/yyyy format");
        }
    }

    private static Date parseFilterDate(String value, String parameter) {
        if (value == null) {
            return null;
        }
        try {
            return Date.from(LocalDateTime.parse(value, FILTER_DATE_FORMAT).toInstant(ZoneOffset.UTC));
        } catch (DateTimeParseException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    parameter + " must be a valid UTC date in dd/MM/yyyy HH:mm:ss format");
        }
    }

    @PostMapping("/batch-processes")
    @ResponseStatus(HttpStatus.CREATED)
    public CreateBatchProcessResponse create(@RequestHeader("Organization") String organization,
                                             @RequestHeader("Orchestration") String orchestration,
                                             @RequestBody CreateBatchProcessRequest request,
                                             @AuthenticationPrincipal Jwt jwt) {
        String organizationName = requiredValue(organization, "Organization");
        String orchestrationName = requiredValue(orchestration, "Orchestration");
        String fileName = requiredValue(request.fileName(), "fileName");
        String uniqueFileName = requiredValue(request.uniqueFileName(), "uniqueFileName");
        if (uniqueFileName.contains("/") || uniqueFileName.contains("\\")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "uniqueFileName must not contain path separators");
        }
        if (request.recordsQuantity() == null || request.recordsQuantity() < 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "recordsQuantity must be a non-negative integer");
        }
        String userId = requireAuthorizedUser(jwt, organizationName);
        String name = infoAuthExtractor.getUserName();
        if (name != null && name.length() > 255) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "The name claim exceeds 255 characters");
        }
        String userName = name != null && !name.isBlank() ? name : null;
        BatchProcess process = processService.create(organizationName, orchestrationName, userId,
                userName, infoAuthExtractor.isAdminToken(), fileName, uniqueFileName, request.recordsQuantity());
        return new CreateBatchProcessResponse(process.getId(), process.getFileName(), process.getUniqueFileName(),
                process.getRecordsQuantity(), process.getBatchStatus().getCode(), process.getBatchStatus().getName(),
                organizationName, orchestrationName);
    }

    private String requireAuthorizedUser(Jwt jwt, String organizationName) {
        if (jwt == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "A valid bearer token is required");
        }
        String userId = infoAuthExtractor.getUserId();
        if (userId == null || userId.isBlank() || userId.length() > 255) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "A valid UserId claim is required");
        }
        Object organizationClaim = jwt.getClaims().get("organizations");
        if (!(organizationClaim instanceof List<?> allowedOrganizations) || allowedOrganizations.stream()
                .filter(String.class::isInstance)
                .map(String.class::cast)
                .filter(value -> value.startsWith(ORGANIZATION_PREFIX))
                .map(value -> value.substring(ORGANIZATION_PREFIX.length()))
                .noneMatch(value -> value.equalsIgnoreCase(organizationName))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Organization is not authorized");
        }
        return userId;
    }

    private static String requiredValue(String value, String field) {
        if (value == null || value.isBlank() || value.strip().length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, field + " must contain between 1 and 255 characters");
        }
        return value.strip();
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail handleRequestFailure(ResponseStatusException exception) {
        LOGGER.warn("Batch process request failed with status {}: {}", exception.getStatusCode().value(),
                exception.getReason());
        return exception.getBody();
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ProblemDetail handleMissingHeader(MissingRequestHeaderException exception) {
        String detail = "Required header '" + exception.getHeaderName() + "' is missing";
        LOGGER.warn("Batch process request rejected: {}", detail);
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ProblemDetail handleInvalidBody(HttpServletRequest request) {
        String detail = request.getRequestURI().equals(request.getContextPath() + "/api/batch-processes/search")
                ? "A JSON object is required with optional startDate and endDate strings in dd/MM/yyyy format, "
                    + "allUsers as a boolean, and userId and timeZone as strings"
                : "A JSON body is required with fileName (or filename) and uniqueFileName as strings and "
                    + "recordsQuantity as a non-negative integer within the 32-bit integer range";
        LOGGER.warn("Batch process request rejected: invalid or missing JSON body");
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
    }

    public record CreateBatchProcessRequest(@JsonAlias("filename")
                                            @JsonDeserialize(using = StrictStringDeserializer.class) String fileName,
                                            @JsonDeserialize(using = StrictStringDeserializer.class)
                                            String uniqueFileName,
                                            @JsonDeserialize(using = StrictIntegerDeserializer.class)
                                            Integer recordsQuantity) {
    }

    public record CreateBatchProcessResponse(Long id, String fileName, String uniqueFileName, Integer recordsQuantity,
                                             String statusCode, String status, String organization,
                                             String orchestration) {
    }

    /**
     * Filtros de búsqueda. Fechas dd/MM/yyyy (días completos en {@code timeZone}, UTC por defecto).
     * Sin {@code allUsers} ni {@code userId}: procesos del usuario del token. {@code allUsers=true}: todos los
     * usuarios; {@code userId}: un usuario específico (ambos solo con rol LATAM_UI_BATCH_ADMIN).
     */
    public record SearchBatchProcessesRequest(
            @JsonDeserialize(using = StrictStringDeserializer.class) String startDate,
            @JsonDeserialize(using = StrictStringDeserializer.class) String endDate,
            @JsonDeserialize(using = StrictBooleanDeserializer.class) Boolean allUsers,
            @JsonDeserialize(using = StrictStringDeserializer.class) String userId,
            @JsonDeserialize(using = StrictStringDeserializer.class) String timeZone) {
    }

    public static class StrictBooleanDeserializer extends StdDeserializer<Boolean> {
        public StrictBooleanDeserializer() {
            super(Boolean.class);
        }

        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_TRUE) && !parser.hasToken(JsonToken.VALUE_FALSE)) {
                return (Boolean) context.handleUnexpectedToken(Boolean.class, parser);
            }
            return parser.getBooleanValue();
        }
    }

    public static class StrictIntegerDeserializer extends StdDeserializer<Integer> {
        public StrictIntegerDeserializer() {
            super(Integer.class);
        }

        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return (Integer) context.handleUnexpectedToken(Integer.class, parser);
            }
            return parser.getIntValue();
        }
    }

    public static class StrictStringDeserializer extends StdDeserializer<String> {
        public StrictStringDeserializer() {
            super(String.class);
        }

        @Override
        public String deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_STRING)) {
                return (String) context.handleUnexpectedToken(String.class, parser);
            }
            return parser.getText();
        }
    }
}
