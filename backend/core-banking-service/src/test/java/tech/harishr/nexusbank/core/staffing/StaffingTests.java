package tech.harishr.nexusbank.core.staffing;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import tech.harishr.nexusbank.core.identity.StaffAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
@Transactional
class StaffingTests {
	@Autowired
	private JdbcClient db;

	private UUID employee(String role) {
		var employee = UUID.randomUUID();
		db.sql("INSERT INTO organization.employees(id,email,role_code,approval_id) VALUES (?,?,?,?)")
				.params(employee,employee+"@example.invalid",role,UUID.randomUUID()).update();
		db.sql("""
				INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status)
				VALUES (?,?,'https://example.invalid/realms/employees',?,'ACTIVE')
				""").params(UUID.randomUUID(),employee,employee.toString()).update();
		return employee;
	}

	@Test
	void approvalReplacesPendingWorkAndCannotCreateTwoEmployees() {
		var om = employee("OM");
		var bm = employee("BM");
		var branch = db.sql("""
				INSERT INTO organization.branches(name,address,city,state,postal_code)
				VALUES ('Test','Road','City','State','123456') RETURNING id
				""").query(UUID.class).single();
		db.sql("""
				INSERT INTO organization.employee_assignments(branch_id,employee_id,manager,assigned_by,reason)
				VALUES (?,?,true,?,'Initial appointment')
				""").params(branch,bm,om).update();
		var access = mock(StaffAccess.class);
		var token = mock(Jwt.class);
		when(access.resolve(token)).thenReturn(new StaffAccess.Access(bm,"BM1","BM",branch));
		var events = new ArrayList<Object>();
		var appointments = new Appointments(db,access,events::add);
		var requests = new StaffRequests(db,access,appointments,org.mockito.Mockito.mock(tech.harishr.nexusbank.core.approval.WorkflowTasks.class));
		var input = new StaffRequests.Application("Test","Teller","teller@example.invalid","9999999999",
				"Teller",LocalDate.now(),"TELLER");
		var id = requests.submit(token,input).get("id");
		assertThat(blockers(branch)).isEqualTo("PENDING_WORK");
		assertThatThrownBy(() -> appointments.decide(token,id,new Appointments.Decision(true,null)))
				.isInstanceOf(ResponseStatusException.class);
		when(access.resolve(token)).thenReturn(new StaffAccess.Access(om,"OM1","OM",null));
		appointments.decide(token,id,new Appointments.Decision(true,null));
		assertThat(blockers(branch)).isEqualTo("EMPLOYEE");
		assertThatThrownBy(() -> appointments.decide(token,id,new Appointments.Decision(true,null)))
				.isInstanceOf(ResponseStatusException.class);
		assertThat(events).hasSize(1);
		var person = ((Appointments.Invitation) events.getFirst()).employee();
		assertThat(db.sql("SELECT branch_id FROM organization.employees WHERE id=?").param(person)
				.query(UUID.class).single()).isEqualTo(branch);
		when(access.resolve(token)).thenReturn(new StaffAccess.Access(UUID.randomUUID(),"BM2","BM",UUID.randomUUID()));
		assertThat(requests.requests(token)).isEmpty();
		assertThat(new StaffDirectory(db,access).list(token)).isEmpty();
	}

	private String blockers(UUID branch) {
		return db.sql("SELECT kind FROM organization.closure_blockers WHERE branch_id=?").param(branch)
				.query(String.class).single();
	}

	@Test
	void retainTwoManagersAndInvalidateTheSuspendedIdentity() {
		var first = employee("OM");
		var second = employee("OM");
		var directory = new StaffDirectory(db,null);
		var change = new StaffDirectory.Change(0L,"SUSPENDED","Leave");
		assertThatThrownBy(() -> directory.transition(first,second,change)).isInstanceOf(ResponseStatusException.class);
		employee("OM");
		directory.transition(first,second,change);
		assertThat(db.sql("SELECT activation_status FROM organization.employee_identities WHERE employee_id=?")
				.param(second).query(String.class).single()).isEqualTo("SUSPENDED");
		assertThatThrownBy(() -> directory.transition(first,first,change)).isInstanceOf(ResponseStatusException.class);
	}

	@Test
	void branchRolesAreFixedAndAdditionalOperationsManagersNeedAnotherApprover() {
		assertThat(StaffRequests.allowed("BM","BO")).isTrue();
		assertThat(StaffRequests.allowed("BM","OM")).isFalse();
		assertThat(StaffRequests.allowed("OM","TELLER")).isFalse();
		assertThat(Appointments.direct("OM")).isFalse();
		assertThat(Appointments.direct("BM")).isTrue();
	}
}
