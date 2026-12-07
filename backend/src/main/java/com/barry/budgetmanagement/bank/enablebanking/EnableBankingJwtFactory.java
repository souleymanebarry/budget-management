package com.barry.budgetmanagement.bank.enablebanking;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;

/**
 * Builds the JWT that authenticates every Enable Banking call (RS256, signed with the application's
 * private key).
 *
 * <p>The key is read on first use, not at startup, so that tests can run without one. Neither the key
 * nor the token is ever logged; errors only mention the key path.
 */
class EnableBankingJwtFactory {

    /**
     * Token lifetime: the API accepts up to 24 h, one hour limits the impact of a leaked token.
     */
    static final Duration TOKEN_LIFETIME = Duration.ofHours(1);

    /**
     * A cached token is renewed this long before it expires.
     */
    static final Duration RENEWAL_MARGIN = Duration.ofMinutes(5);

    private static final String ISSUER = "enablebanking.com";
    private static final String AUDIENCE = "api.enablebanking.com";

    private final EnableBankingProperties properties;
    private final Clock clock;

    private RSASSASigner signer;
    private String token;
    private Instant tokenExpiresAt = Instant.MIN;

    /**
     * Creates the factory; the private key is only read on the first token.
     *
     * @param properties application id and private key path
     * @param clock      clock giving the token issue time
     */
    EnableBankingJwtFactory(EnableBankingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * Returns a valid token, reusing the previous one until shortly before it expires.
     *
     * @return the signed JWT, to send as a bearer token
     * @throws IllegalStateException if the private key cannot be read or used
     */
    synchronized String token() {
        Instant now = clock.instant();
        if (token == null || now.isAfter(tokenExpiresAt.minus(RENEWAL_MARGIN))) {
            Instant expiresAt = now.plus(TOKEN_LIFETIME);
            token = sign(now, expiresAt);
            tokenExpiresAt = expiresAt;
        }
        return token;
    }

    private String sign(Instant issuedAt, Instant expiresAt) {
        JWSHeader header = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .type(JOSEObjectType.JWT)
                .keyID(properties.applicationId())
                .build();
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(AUDIENCE)
                .issueTime(Date.from(issuedAt))
                .expirationTime(Date.from(expiresAt))
                .build();
        SignedJWT jwt = new SignedJWT(header, claims);
        try {
            jwt.sign(signer());
        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign the Enable Banking JWT", e);
        }
        return jwt.serialize();
    }

    private RSASSASigner signer() {
        if (signer == null) {
            signer = new RSASSASigner(readPrivateKey());
        }
        return signer;
    }

    private PrivateKey readPrivateKey() {
        try {
            String pem = Files.readString(properties.privateKeyPath(), StandardCharsets.US_ASCII);
            boolean pkcs1 = pem.contains("BEGIN RSA PRIVATE KEY");
            byte[] der = Base64.getMimeDecoder().decode(pem.replaceAll("-----[^-]+-----", ""));
            if (pkcs1) {
                der = pkcs1ToPkcs8(der);
            }
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            // The cause is kept for diagnosis; the key content never appears in the message.
            throw new IllegalStateException(
                    "Cannot read the Enable Banking private key at " + properties.privateKeyPath()
                            + " (expected an RSA key in PEM format, PKCS#8 or PKCS#1)", e);
        }
    }

    /**
     * Wraps a PKCS#1 RSA key ({@code BEGIN RSA PRIVATE KEY}) in the PKCS#8 structure the JDK reads.
     *
     * @param pkcs1 DER encoding of the PKCS#1 key
     * @return DER encoding of the same key in PKCS#8
     */
    static byte[] pkcs1ToPkcs8(byte[] pkcs1) {
        byte[] versionAndAlgorithm = {
                0x02, 0x01, 0x00,                                                 // version 0
                0x30, 0x0D, 0x06, 0x09, 0x2A, (byte) 0x86, 0x48, (byte) 0x86,     // rsaEncryption OID
                (byte) 0xF7, 0x0D, 0x01, 0x01, 0x01, 0x05, 0x00};                 // + NULL parameters
        byte[] octetString = der((byte) 0x04, pkcs1);
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        content.writeBytes(versionAndAlgorithm);
        content.writeBytes(octetString);
        return der((byte) 0x30, content.toByteArray());
    }

    private static byte[] der(byte tag, byte[] value) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(tag);
        int length = value.length;
        if (length < 0x80) {
            out.write(length);
        } else if (length < 0x100) {
            out.write(0x81);
            out.write(length);
        } else if (length < 0x10000) {
            out.write(0x82);
            out.write(length >> 8);
            out.write(length);
        } else {
            out.write(0x83);
            out.write(length >> 16);
            out.write(length >> 8);
            out.write(length);
        }
        out.writeBytes(value);
        return out.toByteArray();
    }
}
