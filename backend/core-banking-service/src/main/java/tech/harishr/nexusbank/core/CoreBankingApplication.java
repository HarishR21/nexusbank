package tech.harishr.nexusbank.core;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.context.annotation.Import;
import tech.harishr.nexusbank.common.web.MvcDiagnostics;

@SpringBootApplication
@Import(MvcDiagnostics.class)
public class CoreBankingApplication {

	public static void main(String[] args) {
		SpringApplication.run(CoreBankingApplication.class, args);
	}

}
