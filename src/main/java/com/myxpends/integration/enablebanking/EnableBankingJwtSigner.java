package com.myxpends.integration.enablebanking;

import com.myxpends.config.EnableBankingProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

/**
 * Creates the RS256-signed JWT that authorizes every Enable Banking API call.
 * Tokens live 1 hour (API maximum: 24 h) and are reused until 5 minutes before expiry.
 */
@Component
@ConditionalOnProperty(prefix = "enablebanking", name = "app-id")
public class EnableBankingJwtSigner {

    static final Duration TOKEN_TTL = Duration.ofHours(1);
    private static final Duration RENEW_BEFORE_EXPIRY = Duration.ofMinutes(5);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();

    private final String appId;
    private final PrivateKey privateKey;
    private final Clock clock;

    private String cachedToken;
    private Instant cachedExpiry = Instant.MIN;

    @Autowired
    public EnableBankingJwtSigner(EnableBankingProperties properties) {
        this(properties.appId(), readPrivateKey(properties.keyPath()), Clock.systemUTC());
    }

    EnableBankingJwtSigner(String appId, PrivateKey privateKey, Clock clock) {
        this.appId = appId;
        this.privateKey = privateKey;
        this.clock = clock;
    }

    public synchronized String token() {
        Instant now = clock.instant();
        if (cachedToken == null || now.isAfter(cachedExpiry.minus(RENEW_BEFORE_EXPIRY))) {
            cachedExpiry = now.plus(TOKEN_TTL);
            cachedToken = sign(now, cachedExpiry);
        }
        return cachedToken;
    }

    private String sign(Instant issuedAt, Instant expiresAt) {
        String header = "{\"typ\":\"JWT\",\"alg\":\"RS256\",\"kid\":\"" + appId + "\"}";
        String payload = "{\"iss\":\"enablebanking.com\",\"aud\":\"api.enablebanking.com\",\"iat\":"
                + issuedAt.getEpochSecond() + ",\"exp\":" + expiresAt.getEpochSecond() + "}";
        String signingInput = b64(header) + "." + b64(payload);
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + B64.encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not sign Enable Banking JWT", e);
        }
    }

    private static String b64(String json) {
        return B64.encodeToString(json.getBytes(StandardCharsets.UTF_8));
    }

    /** Reads a PKCS#8 PEM ("-----BEGIN PRIVATE KEY-----"). */
    static PrivateKey readPrivateKey(Path path) {
        if (path == null) {
            throw new IllegalStateException("enablebanking.key-path is not set");
        }
        String pem;
        try {
            pem = Files.readString(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read Enable Banking private key at " + path, e);
        }
        if (pem.contains("BEGIN RSA PRIVATE KEY")) {
            throw new IllegalStateException("Key at " + path + " is PKCS#1. Convert it with: "
                    + "openssl pkcs8 -topk8 -nocrypt -in old.pem -out new.pem");
        }
        String base64 = pem.replaceAll("-----(BEGIN|END) PRIVATE KEY-----", "").replaceAll("\\s", "");
        try {
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Key at " + path + " is not a valid PKCS#8 RSA private key", e);
        }
    }
}
