package com.barry.budgetmanagement;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    // The container lifecycle is managed by Spring: the bean is closed when the context shuts down.
    // A try-with-resources would stop it right after creation.
    @Bean
    @ServiceConnection
    @SuppressWarnings({"resource", "java:S2095"})
    PostgreSQLContainer postgresContainer() {
        // Same image and built-in collation as compose.yaml.
        return new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"))
                .withEnv("POSTGRES_INITDB_ARGS", "--locale-provider=builtin --builtin-locale=C.UTF-8");
    }

}
