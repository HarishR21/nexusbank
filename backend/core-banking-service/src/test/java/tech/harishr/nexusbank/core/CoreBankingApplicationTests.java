package tech.harishr.nexusbank.core;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class CoreBankingApplicationTests {

	@Test
	void startsWithExpectedWebStackAndServiceName(@Autowired ApplicationContext context) {
		assertThat(context).isInstanceOf(WebApplicationContext.class);
		assertThat(context.getEnvironment().getProperty("spring.application.name")).isEqualTo("core-banking-service");
	}

}
