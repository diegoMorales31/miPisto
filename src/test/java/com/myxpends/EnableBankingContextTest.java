package com.myxpends;

import com.myxpends.integration.enablebanking.EnableBankingTransactionSource;
import com.myxpends.service.BankConnectionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

/** The application starts with Enable Banking switched on (throwaway key, no network calls). */
@SpringBootTest
class EnableBankingContextTest {

    @DynamicPropertySource
    static void enableBanking(DynamicPropertyRegistry registry) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        Path key = Files.createTempFile("myxpends-test", ".pem");
        key.toFile().deleteOnExit();
        Files.writeString(key, "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(generator.generateKeyPair().getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");
        registry.add("enablebanking.app-id", () -> "test-app");
        registry.add("enablebanking.key-path", key::toString);
    }

    @Autowired
    BankConnectionService bankConnectionService;

    @Autowired
    EnableBankingTransactionSource transactionSource;

    @Test
    void enableBankingBeansAreWired() {
        assertThat(bankConnectionService).isNotNull();
        assertThat(transactionSource.name()).isEqualTo("enablebanking");
    }
}
