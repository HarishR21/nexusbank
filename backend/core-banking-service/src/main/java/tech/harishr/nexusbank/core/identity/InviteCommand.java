package tech.harishr.nexusbank.core.identity;

import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration(proxyBeanMethods = false)
@Profile("staff-admin")
class InviteCommand {
	@Bean
	ApplicationRunner issueInvitation(StaffInvitations invitations, @Value("${STAFF_ID}") UUID employee,
			@Value("${STAFF_APPROVAL_ID}") UUID approval, @Value("${STAFF_REQUEST_ID}") UUID request) {
		return args -> invitations.invite(employee, approval, request);
	}
}
