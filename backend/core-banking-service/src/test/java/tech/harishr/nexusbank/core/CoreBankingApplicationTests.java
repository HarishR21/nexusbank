package tech.harishr.nexusbank.core;

import java.sql.DriverManager;
import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@SpringBootTest
class CoreBankingApplicationTests {

	@Test
	void runtimeCannotConnectToCustomerDatabase(@Autowired JdbcTemplate jdbc, @Autowired Environment env) {
		assertThat(jdbc.queryForObject("select current_user", String.class)).isEqualTo("core_user");
		String url = "jdbc:postgresql://" + env.getRequiredProperty("DB_ENDPOINT") + "/nexusbank_customer";
		assertThatExceptionOfType(SQLException.class).isThrownBy(() -> {
			try (var connection = DriverManager.getConnection(url, "core_user",
					env.getRequiredProperty("CORE_USER_PASSWORD"))) {
				// A successful connection would violate service isolation.
			}
		}).satisfies(error -> assertThat(error.getSQLState()).isEqualTo("42501"));
	}

	@Test
	void startsWithExpectedWebStackAndServiceName(@Autowired ApplicationContext context) {
		assertThat(context).isInstanceOf(WebApplicationContext.class);
		assertThat(context.getEnvironment().getProperty("spring.application.name")).isEqualTo("core-banking-service");
	}

}
