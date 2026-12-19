package tech.harishr.nexusbank.customer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.context.annotation.Import;
import tech.harishr.nexusbank.common.web.MvcDiagnostics;

@SpringBootApplication
@Import(MvcDiagnostics.class)
public class CustomerServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(CustomerServiceApplication.class, args);
	}

}
