package com.myxpends.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.net.URI;
import java.nio.file.Path;

/**
 * Settings under {@code enablebanking.*}, normally in the git-ignored {@code config/application.yml}.
 * The Enable Banking integration is switched on only when {@code app-id} is set.
 *
 * @param appId       application ID from the Enable Banking Control Panel (also the JWT "kid")
 * @param keyPath     private key (.pem, PKCS#8) — keep it outside the project
 * @param redirectUrl must match a redirect URL registered for the application
 * @param country     ISO country of the banks to offer
 * @param psuType     "personal" or "business"
 */
@ConfigurationProperties("enablebanking")
public record EnableBankingProperties(
        String appId,
        Path keyPath,
        @DefaultValue("https://api.enablebanking.com") URI apiUrl,
        @DefaultValue("https://localhost:8443/bank/callback") String redirectUrl,
        @DefaultValue("ES") String country,
        @DefaultValue("personal") String psuType) {

    public boolean isConfigured() {
        return appId != null && !appId.isBlank();
    }
}
