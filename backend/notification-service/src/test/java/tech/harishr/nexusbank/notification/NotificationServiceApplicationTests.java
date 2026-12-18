package tech.harishr.nexusbank.notification;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class NotificationServiceApplicationTests {

	@Test
	void startsWithExpectedWebStackAndServiceName(@Autowired ApplicationContext context) {
		assertThat(context).isInstanceOf(WebApplicationContext.class);
		assertThat(context.getEnvironment().getProperty("spring.application.name")).isEqualTo("notification-service");
	}

}
