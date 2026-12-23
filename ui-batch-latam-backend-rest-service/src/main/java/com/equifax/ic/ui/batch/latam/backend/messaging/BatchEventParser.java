package com.equifax.ic.ui.batch.latam.backend.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns a raw Pub/Sub message into a {@link BatchEvent}. Throws {@link IllegalArgumentException}
 * when the message cannot be interpreted, so callers can discard it instead of redelivering it.
 */
@Component
public class BatchEventParser {
    private static final Pattern DAG_NAME = Pattern.compile("^([^_]+)_(.+)_dag$");
    private final JsonMapper mapper = JsonMapper.builder().build();

    public BatchEvent parse(String messageId, Map<String, String> attributes, String payload) {
        JsonNode root;
        try {
            root = mapper.readTree(payload);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("Payload is not valid JSON", exception);
        }
        if (root == null || !root.isObject()) {
            throw new IllegalArgumentException("Payload must be a JSON object");
        }
        JsonNode data = root.path("data");
        JsonNode metadata = data.path("metadata");

        String type = firstNonBlank(attributes.get("type"), text(root, "type"));
        String instanceId = text(data, "instanceId");
        if (type == null || instanceId == null) {
            throw new IllegalArgumentException("Event type and data.instanceId are required");
        }
        String eventId = firstNonBlank(text(root, "id"), attributes.get("uniqueEventId"), messageId);
        if (eventId == null) {
            throw new IllegalArgumentException("Event id is required");
        }
        String buCode = firstNonBlank(attributes.get("buCode"), text(data, "bu-code"), text(data, "bu"));

        String organization = null;
        String orchestration = null;
        String dagName = text(metadata, "dagName");
        if (dagName != null) {
            Matcher matcher = DAG_NAME.matcher(dagName);
            if (matcher.matches()) {
                organization = matcher.group(1);
                orchestration = matcher.group(2);
            }
        }
        Instant occurredAt = parseTime(firstNonBlank(text(data, "timeStamp"), text(data, "eventTime")));
        return new BatchEvent(eventId, type, BatchEvent.Category.fromType(type),
                BatchEvent.ProcessType.fromValue(text(metadata, "processType")), instanceId, buCode,
                organization, orchestration, occurredAt, payload);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() && !value.textValue().isBlank() ? value.textValue().strip() : null;
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value.strip();
            }
        }
        return null;
    }

    // The platform publishes UTC timestamps without an offset.
    private static Instant parseTime(String value) {
        if (value == null) {
            return null;
        }
        try {
            return LocalDateTime.parse(value.replace(' ', 'T')).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException exception) {
            return null;
        }
    }
}
