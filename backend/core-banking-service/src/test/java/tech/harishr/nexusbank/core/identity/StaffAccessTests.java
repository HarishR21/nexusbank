package tech.harishr.nexusbank.core.identity;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StaffAccessTests {
	@Test
	void invitationExpiresAtTheBoundaryAndCannotBeReplayed() {
		var expiry = Instant.parse("2026-12-24T12:00:00Z");
		assertThat(StaffAccess.usable("PENDING", expiry, expiry.minusSeconds(1))).isTrue();
		assertThat(StaffAccess.usable("PENDING", expiry, expiry)).isFalse();
		assertThat(StaffAccess.usable("PENDING", expiry, expiry.plusSeconds(1))).isFalse();
		for (String status : new String[]{"SUPERSEDED", "EXPIRED", "REVOKED", "CONSUMED"}) {
			assertThat(StaffAccess.usable(status, expiry, expiry.minusSeconds(1))).isFalse();
		}
	}

	@Test
	void officerAndTellerRecoveryRequireTheirOwnBranchManager() {
		var branch = UUID.randomUUID();
		var manager = staff("BM", branch);
		for (String role : new String[]{"BO", "TELLER"}) {
			var target = staff(role, branch);
			assertThat(manager.canRecover(target)).isTrue();
			assertThat(staff("BM", UUID.randomUUID()).canRecover(target)).isFalse();
			assertThat(staff("OM", null).canRecover(target)).isFalse();
			assertThat(staff("BO", branch).canRecover(target)).isFalse();
		}
		assertThat(staff("BM", null).canRecover(staff("BO", null))).isFalse();
	}

	@Test
	void headOfficeNeedsIndependentOperationsApproval() {
		var manager = staff("OM", null);
		assertThat(manager.canRecover(manager)).isFalse();
		assertThat(manager.canRecover(staff("OM", null))).isTrue();
		assertThat(manager.canRecover(staff("AUDITOR", null))).isTrue();
		assertThat(manager.canRecover(staff("BM", UUID.randomUUID()))).isTrue();
		assertThat(manager.canRecover(staff("UNKNOWN", null))).isFalse();
	}

	private StaffAccess.Access staff(String role, UUID branch) {
		return new StaffAccess.Access(UUID.randomUUID(), "Synthetic", role, branch);
	}
}
