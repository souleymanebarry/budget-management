package com.barry.budgetmanagement.bank.enablebanking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.RSASSAVerifier;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.Base64;
import lombok.SneakyThrows;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Keys are generated for the test run only; no key file is stored in the repository.
 */
class EnableBankingJwtFactoryTest {

    private static final Instant NOW = Instant.parse("2030-01-15T10:00:00Z");

    private static KeyPair keyPair;

    @TempDir
    Path tempDir;

    @BeforeAll
    @SneakyThrows
    static void generateKey() {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        keyPair = generator.generateKeyPair();
    }

    @Test
    @SneakyThrows
    void signsTokenWithExpectedHeaderAndClaims() {
        Path key = writePem("PRIVATE KEY", keyPair.getPrivate().getEncoded());

        SignedJWT jwt = SignedJWT.parse(factory(key, Clock.fixed(NOW, ZoneOffset.UTC)).token());

        assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) keyPair.getPublic()))).isTrue();
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(jwt.getHeader().getType()).isEqualTo(JOSEObjectType.JWT);
        assertThat(jwt.getHeader().getKeyID()).isEqualTo("fake-app-id");
        assertThat(jwt.getJWTClaimsSet().getIssuer()).isEqualTo("enablebanking.com");
        assertThat(jwt.getJWTClaimsSet().getAudience()).containsExactly("api.enablebanking.com");
        assertThat(jwt.getJWTClaimsSet().getIssueTime().toInstant()).isEqualTo(NOW);
        assertThat(jwt.getJWTClaimsSet().getExpirationTime().toInstant()).isEqualTo(NOW.plus(Duration.ofHours(1)));
    }

    @Test
    @SneakyThrows
    void readsPkcs1Key() {
        // For a 2048-bit key, the PKCS#8 encoding is a 26-byte header followed by the PKCS#1 key.
        byte[] pkcs8 = keyPair.getPrivate().getEncoded();
        byte[] pkcs1 = Arrays.copyOfRange(pkcs8, 26, pkcs8.length);
        Path key = writePem("RSA PRIVATE KEY", pkcs1);

        SignedJWT jwt = SignedJWT.parse(factory(key, Clock.fixed(NOW, ZoneOffset.UTC)).token());

        assertThat(jwt.verify(new RSASSAVerifier((RSAPublicKey) keyPair.getPublic()))).isTrue();
        assertThat(EnableBankingJwtFactory.pkcs1ToPkcs8(pkcs1)).isEqualTo(pkcs8);
    }

    @Test
    @SneakyThrows
    void reusesTokenUntilShortlyBeforeExpiry() {
        Path key = writePem("PRIVATE KEY", keyPair.getPrivate().getEncoded());
        MutableClock clock = new MutableClock(NOW);
        EnableBankingJwtFactory factory = factory(key, clock);

        String first = factory.token();
        clock.now = NOW.plus(Duration.ofMinutes(54));
        assertThat(factory.token()).isSameAs(first);

        clock.now = NOW.plus(Duration.ofMinutes(56));
        assertThat(factory.token()).isNotEqualTo(first);
    }

    @Test
    @SneakyThrows
    void failsWithoutRevealingKeyContent() {
        Path key = Files.writeString(tempDir.resolve("not-a-key.txt"), "fake-secret-content");

        EnableBankingJwtFactory factory = factory(key, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThatThrownBy(factory::token)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(key.toString())
                .hasMessageNotContaining("fake-secret-content");
    }

    private Path writePem(String type, byte[] der) throws IOException {
        String pem = "-----BEGIN " + type + "-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der)
                + "\n-----END " + type + "-----\n";
        return Files.writeString(tempDir.resolve("test-key.txt"), pem);
    }

    private static EnableBankingJwtFactory factory(Path key, Clock clock) {
        return new EnableBankingJwtFactory(new EnableBankingProperties("fake-app-id", key,
                URI.create("https://localhost:8443/callback"), URI.create("https://api.example.test")), clock);
    }

    private static final class MutableClock extends Clock {
        private Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
