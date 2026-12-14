package com.mipisto;

import com.mipisto.integration.DemoTransactionSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:demotest;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@ActiveProfiles("demo")
class DemoProfileTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void demoProfileTurnsTheDemoSourceOn() {
        assertThat(context.getBeanNamesForType(DemoTransactionSource.class)).hasSize(1);
    }
}
