package com.barry.budgetmanagement;

import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;

import com.github.tomakehurst.wiremock.WireMockServer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPairGenerator;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.jdbc.Sql;

/**
 * Common setup of the integration tests ({@code *IT}, run by failsafe during {@code verify}).
 *
 * <p>Every IT extends this class and adds no configuration of its own: an identical configuration lets Spring
 * reuse a single context (one application startup and one Liquibase run for the whole suite).
 * <ul>
 *     <li><b>Schema</b>: the production Liquibase changelog, so that the real migrations are tested.</li>
 *     <li><b>Data</b>: {@code scripts/data-it.sql}, reloaded before each test. Invented data only.</li>
 *     <li><b>PostgreSQL</b>: Testcontainers, same image as compose.yaml ({@link TestcontainersConfiguration}).</li>
 *     <li><b>Enable Banking</b>: faked by {@link #BANK}, a WireMock server started once and reset before
 *     each test. The JWT is really signed, with an RSA key generated for the run in a temporary file.</li>
 *     <li><b>Time</b>: {@link #CLOCK}, set back to {@link #NOW} before each test; a test may move it.</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "it"})
@Import({TestcontainersConfiguration.class, AbstractIntegrationTest.ClockConfiguration.class})
@Sql(scripts = "classpath:scripts/data-it.sql")
public abstract class AbstractIntegrationTest {

    /**
     * Default current time: Wednesday 2030-03-13, 10:00 UTC, the week after the reference week of the dataset.
     */
    protected static final Instant NOW = Instant.parse("2030-03-13T10:00:00Z");

    /**
     * Application clock, shared by all the tests of the suite.
     */
    protected static final MutableClock CLOCK = new MutableClock(NOW);

    /**
     * Fake Enable Banking API. Started once for the whole test JVM, like the context that points to it.
     */
    protected static final WireMockServer BANK = new WireMockServer(wireMockConfig().dynamicPort());

    /**
     * Private key signing the Enable Banking JWT: generated for this run, deleted when the JVM exits.
     */
    private static final Path PRIVATE_KEY = generatePrivateKey();

    static {
        BANK.start();
    }

    @DynamicPropertySource
    static void bankSettings(DynamicPropertyRegistry registry) {
        registry.add("enable-banking.api-base-url", BANK::baseUrl);
        registry.add("enable-banking.private-key-path", PRIVATE_KEY::toString);
    }

    @BeforeEach
    void resetSharedState() {
        CLOCK.set(NOW);
        BANK.resetAll();
    }

    private static Path generatePrivateKey() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            byte[] pkcs8 = generator.generateKeyPair().getPrivate().getEncoded();
            String pem = "-----BEGIN PRIVATE KEY-----\n"
                    + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(pkcs8)
                    + "\n-----END PRIVATE KEY-----\n";
            Path file = Files.createTempFile("it-enable-banking-", ".key");
            file.toFile().deleteOnExit();
            Files.writeString(file, pem, StandardCharsets.US_ASCII);
            return file;
        } catch (GeneralSecurityException | IOException e) {
            throw new IllegalStateException("Cannot generate the test private key", e);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfiguration {

        @Bean
        @Primary
        Clock testClock() {
            return CLOCK;
        }
    }
}
