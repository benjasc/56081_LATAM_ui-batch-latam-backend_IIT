package com.equifax.ic.ui.batch.latam.backend;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOrchestration;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOrganization;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOutput;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOutputResult;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOutputResultId;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcessDetail;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchStatus;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUser;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchUserDetail;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EntityAccessorsTest {

    @Test
    void accessorsRetainTheirNamesAndBehavior() throws ReflectiveOperationException {
        List<Class<?>> classes = List.of(
                BatchOrchestration.class, BatchOrganization.class, BatchOutput.class,
                BatchOutputResult.class, BatchOutputResultId.class, BatchProcess.class,
                BatchProcessDetail.class, BatchStatus.class, BatchUser.class, BatchUserDetail.class);

        for (Class<?> type : classes) {
            Object entity = type.getConstructor().newInstance();
            for (Field field : type.getDeclaredFields()) {
                String name = field.getName();
                String suffix = type == BatchUser.class && name.equals("isAdmin")
                        ? "Admin" : Character.toUpperCase(name.charAt(0)) + name.substring(1);
                Object value = valueFor(field.getType());
                type.getMethod("set" + suffix, field.getType()).invoke(entity, value);
                assertSame(value, type.getMethod("get" + suffix).invoke(entity),
                        () -> type.getSimpleName() + "." + name);
            }
        }
    }

    @Test
    void userAdminPropertyKeepsItsExistingJsonName() {
        BatchUser user = new BatchUser();
        user.setAdmin(true);

        JsonNode json = new ObjectMapper().valueToTree(user);
        assertTrue(json.get("admin").booleanValue());
        assertFalse(json.has("isAdmin"));
    }

    @Test
    void processConstructorAndCompositeKeyEqualityRemainUnchanged() {
        assertNotNull(new BatchProcess().getBatchOutputResults());
        assertTrue(new BatchProcess().getBatchOutputResults().isEmpty());

        BatchOutputResultId first = new BatchOutputResultId();
        first.setOutput(1L);
        first.setProcess(2L);
        BatchOutputResultId second = new BatchOutputResultId();
        second.setOutput(1L);
        second.setProcess(2L);

        assertEquals(first, second);
        assertEquals(first.hashCode(), second.hashCode());
        second.setProcess(3L);
        assertNotEquals(first, second);
    }

    private static Object valueFor(Class<?> type) throws ReflectiveOperationException {
        if (type == String.class) {
            return "value";
        }
        if (type == Long.class) {
            return 42L;
        }
        if (type == Integer.class) {
            return 42;
        }
        if (type == Boolean.class) {
            return Boolean.TRUE;
        }
        if (type == Date.class) {
            return new Date(12345);
        }
        if (type == List.class) {
            return new ArrayList<>();
        }
        return type.getConstructor().newInstance();
    }
}
