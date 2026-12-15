package com.equifax.ic.ui.batch.latam.backend.persistence;

import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOutput;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOutputResult;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchOutputResultId;
import com.equifax.ic.ui.batch.latam.backend.domain.entity.persistence.BatchProcess;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class PersistenceSchemaTest {

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private DataSource dataSource;

    @Test
    void createsAllEntityTablesAndPersistsCompositeRelationships() throws Exception {
        Set<String> tables = new HashSet<>();
        try (Connection connection = dataSource.getConnection();
             ResultSet result = connection.getMetaData().getTables(null, connection.getSchema(), "%", new String[]{"TABLE"})) {
            while (result.next()) {
                tables.add(result.getString("TABLE_NAME").toLowerCase(Locale.ROOT));
            }
        }
        assertTrue(tables.containsAll(Set.of("batch_orchestration", "batch_organization", "batch_output",
                "batch_output_result", "batch_process", "batch_process_detail", "batch_status",
                "batch_user", "batch_user_detail")), () -> "Missing expected tables: " + tables);

        BatchOutput output = new BatchOutput();
        output.setOutputName("example");
        entityManager.persist(output);
        BatchProcess process = new BatchProcess();
        process.setFileName("example.csv");
        entityManager.persist(process);
        BatchOutputResult result = new BatchOutputResult();
        result.setOutput(output);
        result.setProcess(process);
        result.setRecords_quantity(5);
        entityManager.persist(result);
        entityManager.flush();

        BatchOutputResultId id = new BatchOutputResultId();
        id.setOutput(output.getId());
        id.setProcess(process.getId());
        entityManager.clear();
        BatchOutputResult saved = entityManager.find(BatchOutputResult.class, id);
        assertNotNull(saved);
        assertEquals(5, saved.getRecords_quantity());
        assertEquals("example.csv", saved.getProcess().getFileName());
    }
}
