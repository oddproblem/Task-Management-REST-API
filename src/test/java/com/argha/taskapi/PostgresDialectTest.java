package com.argha.taskapi;

import com.argha.taskapi.repository.TaskRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;

import javax.sql.DataSource;
import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Runs only when SPRING_DATASOURCE_URL points at PostgreSQL (GitHub Actions starts a postgres:16
 * service and sets it). Proves the suite really ran on PostgreSQL, and checks the optional-filter
 * query with every filter null, which is the case PostgreSQL is strictest about parameter types.
 */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "SPRING_DATASOURCE_URL", matches = "jdbc:postgresql:.*")
class PostgresDialectTest {

    @Autowired
    private DataSource dataSource;
    @Autowired
    private TaskRepository taskRepository;

    @Test
    void runsOnPostgres() throws Exception {
        try (Connection c = dataSource.getConnection()) {
            assertEquals("PostgreSQL", c.getMetaData().getDatabaseProductName());
        }
    }

    @Test
    void searchWithAllFiltersNull_works() {
        assertTrue(taskRepository.search(null, null, null, null, null, PageRequest.of(0, 10))
                .getTotalElements() >= 0);
    }
}
