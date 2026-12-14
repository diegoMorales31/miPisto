package com.mipisto;

import com.mipisto.integration.DemoTransactionSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

import java.time.Clock;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class MiPistoApplicationTests {

	@Autowired
	private ApplicationContext context;

	@Test
	void contextLoads() {
	}

	@Test
	void demoDataIsOffUnlessTheDemoProfileIsChosen() {
		assertThat(context.getBeanNamesForType(DemoTransactionSource.class)).isEmpty();
	}

	@Test
	void theAppClockRunsOnMadridTime() {
		assertThat(context.getBean(Clock.class).getZone()).isEqualTo(ZoneId.of("Europe/Madrid"));
	}
}
