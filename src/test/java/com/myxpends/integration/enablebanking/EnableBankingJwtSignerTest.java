package com.myxpends.integration.enablebanking;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnableBankingJwtSignerTest {

    private static KeyPair keyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static String decode(String part) {
        return new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8);
    }

    @Test
    void producesVerifiableRs256TokenWithRequiredClaims() throws Exception {
        KeyPair keys = keyPair();
        Instant now = Instant.parse("2026-11-26T10:00:00Z");
        var signer = new EnableBankingJwtSigner("app-123", keys.getPrivate(), Clock.fixed(now, ZoneOffset.UTC));

        String[] parts = signer.token().split("\\.");

        assertThat(parts).hasSize(3);
        assertThat(decode(parts[0])).isEqualTo("{\"typ\":\"JWT\",\"alg\":\"RS256\",\"kid\":\"app-123\"}");
        assertThat(decode(parts[1])).contains("\"iss\":\"enablebanking.com\"", "\"aud\":\"api.enablebanking.com\"",
                "\"iat\":" + now.getEpochSecond(), "\"exp\":" + now.plus(EnableBankingJwtSigner.TOKEN_TTL).getEpochSecond());
        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(keys.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
    }

    @Test
    void reusesTokenUntilCloseToExpiry() throws Exception {
        KeyPair keys = keyPair();
        var clock = new MutableClock(Instant.parse("2026-11-26T10:00:00Z"));
        var signer = new EnableBankingJwtSigner("app", keys.getPrivate(), clock);

        String first = signer.token();
        clock.now = clock.now.plusSeconds(30 * 60);
        assertThat(signer.token()).isEqualTo(first);
        clock.now = clock.now.plusSeconds(26 * 60);
        assertThat(signer.token()).isNotEqualTo(first);
    }

    @Test
    void readsPkcs8PemAndRejectsPkcs1(@TempDir Path dir) throws Exception {
        KeyPair keys = keyPair();
        Path pem = dir.resolve("key.pem");
        Files.writeString(pem, "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(keys.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        assertThat(EnableBankingJwtSigner.readPrivateKey(pem)).isEqualTo(keys.getPrivate());

        Path pkcs1 = dir.resolve("old.pem");
        Files.writeString(pkcs1, "-----BEGIN RSA PRIVATE KEY-----\nAAAA\n-----END RSA PRIVATE KEY-----\n");
        assertThatThrownBy(() -> EnableBankingJwtSigner.readPrivateKey(pkcs1)).hasMessageContaining("PKCS#1");
    }

    private static final class MutableClock extends Clock {
        Instant now;

        MutableClock(Instant now) {
            this.now = now;
        }

        @Override
        public java.time.ZoneId getZone() {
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
