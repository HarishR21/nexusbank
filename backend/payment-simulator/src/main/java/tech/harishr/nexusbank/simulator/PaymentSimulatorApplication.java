package tech.harishr.nexusbank.simulator;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import org.springframework.context.annotation.Import;
import tech.harishr.nexusbank.common.web.MvcDiagnostics;

@SpringBootApplication
@Import(MvcDiagnostics.class)
public class PaymentSimulatorApplication {

	public static void main(String[] args) {
		SpringApplication.run(PaymentSimulatorApplication.class, args);
	}

}
