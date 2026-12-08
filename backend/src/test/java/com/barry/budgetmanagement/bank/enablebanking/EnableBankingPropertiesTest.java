package com.barry.budgetmanagement.bank.enablebanking;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class EnableBankingPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(EnableBankingConfiguration.class)
            .withBean(Clock.class, Clock::systemUTC)
            .withPropertyValues(
                    "enable-banking.aspsp.name=Fake Bank",
                    "enable-banking.aspsp.country=FR",
                    "enable-banking.aspsp.psu-type=personal");

    @TempDir
    Path tempDir;

    @Test
    void bindsSettingsAndDefaults() throws IOException {
        Path key = Files.createFile(tempDir.resolve("fake-key.txt"));

        runner.withPropertyValues(
                        "enable-banking.application-id=fake-app-id",
                        "enable-banking.private-key-path=" + key,
                        "enable-banking.redirect-url=https://localhost:8443/callback")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    EnableBankingProperties properties = context.getBean(EnableBankingProperties.class);
                    assertThat(properties.applicationId()).isEqualTo("fake-app-id");
                    assertThat(properties.privateKeyPath()).isEqualTo(key);
                    assertThat(properties.redirectUrl()).isEqualTo(URI.create("https://localhost:8443/callback"));
                    assertThat(properties.apiBaseUrl()).isEqualTo(URI.create("https://api.enablebanking.com"));
                });
    }

    @Test
    void failsWhenApplicationIdIsMissing() throws IOException {
        Path key = Files.createFile(tempDir.resolve("fake-key.txt"));

        runner.withPropertyValues("enable-banking.private-key-path=" + key)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("applicationId"));
    }

    @Test
    void failsWhenPrivateKeyPathIsMissing() {
        runner.withPropertyValues("enable-banking.application-id=fake-app-id")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("privateKeyPath"));
    }

    @Test
    void failsWhenRedirectUrlIsMissing() throws IOException {
        Path key = Files.createFile(tempDir.resolve("fake-key.txt"));

        runner.withPropertyValues(
                        "enable-banking.application-id=fake-app-id",
                        "enable-banking.private-key-path=" + key)
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("redirectUrl"));
    }

    @Test
    void failsWhenRedirectUrlIsEmpty() throws IOException {
        Path key = Files.createFile(tempDir.resolve("fake-key.txt"));

        // As bound from application.yaml when ENABLE_BANKING_REDIRECT_URL is not set.
        runner.withPropertyValues(
                        "enable-banking.application-id=fake-app-id",
                        "enable-banking.private-key-path=" + key,
                        "enable-banking.redirect-url=")
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("redirectUrl"));
    }

    @Test
    void failsWhenPrivateKeyFileDoesNotExist() {
        runner.withPropertyValues(
                        "enable-banking.application-id=fake-app-id",
                        "enable-banking.private-key-path=" + tempDir.resolve("missing.txt"))
                .run(context -> assertThat(context).hasFailed()
                        .getFailure().rootCause().hasMessageContaining("readable private key file"));
    }

    @Test
    void toStringHidesApplicationId() {
        var properties = new EnableBankingProperties("fake-app-id", Path.of("/keys/fake.txt"),
                URI.create("https://localhost:8443/callback"), URI.create("https://api.enablebanking.com"));

        assertThat(properties.toString()).doesNotContain("fake-app-id").contains("applicationId=***");
    }
}
