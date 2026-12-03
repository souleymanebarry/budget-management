package com.barry.budgetmanagement;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

@Import(TestcontainersConfiguration.class)
@ActiveProfiles("test")
@SpringBootTest
class BudgetManagementApplicationTests {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void contextLoads() {
    }

    @Test
    void databaseUsesBuiltinCollation() {
        String provider = jdbcTemplate.queryForObject(
                "select datlocprovider from pg_database where datname = current_database()", String.class);

        // 'b' = builtin locale provider (PostgreSQL 17+).
        assertThat(provider).isEqualTo("b");
    }

}
