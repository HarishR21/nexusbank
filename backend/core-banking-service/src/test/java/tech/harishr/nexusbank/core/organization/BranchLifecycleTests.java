package tech.harishr.nexusbank.core.organization;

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
class BranchLifecycleTests {
	@Autowired
	private JdbcClient db;
	private static final String ISSUER = "https://example.invalid/realms/employees";

	private UUID createEmployee(String role) {
		UUID employee = UUID.randomUUID();
		db.sql("INSERT INTO organization.employees(id,email,role_code,approval_id) VALUES (?,?,?,?)")
				.params(employee,employee+"@example.invalid",role,UUID.randomUUID()).update();
		db.sql("""
				INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status)
				VALUES (?,?,?,?,'ACTIVE')
				""").params(UUID.randomUUID(),employee,ISSUER,employee.toString()).update();
		return employee;
	}

	@Test
	void activateOnlyWithManagerAndEndHandoverAfterLastAccountMoves() {
		var om = createEmployee("OM");
		var bm = createEmployee("BM");
		var token = Jwt.withTokenValue("sample").header("alg","none").issuer(ISSUER).subject("sample").build();
		var staff = mock(StaffAccess.class);
		var operations = new StaffAccess.Access(om,"OM1","OM",null);
		when(staff.resolve(token)).thenReturn(operations);
		var branches = new Branches(db,staff);
		var directory = new BranchDirectory(db,staff,branches,null,null,"test");
		var closure = new BranchClosure(db,branches,staff,org.mockito.Mockito.mock(tech.harishr.nexusbank.core.approval.WorkflowTasks.class),
				new tech.harishr.nexusbank.core.approval.Execution(db));
		var id = branches.create(token,new Branches.Details("Branch","Road","City","State","123456",null)).get("id");
		assertThatThrownBy(() -> directory.transition(token,id,new BranchDirectory.Transition(0L,"ACTIVE","Open")))
				.isInstanceOf(ResponseStatusException.class);
		branches.appoint(token,id,new Branches.Appointment(0L,bm,null,"Appoint"));
		assertThatThrownBy(() -> branches.appoint(token,id,new Branches.Appointment(0L,bm,null,"Stale")))
				.isInstanceOf(ResponseStatusException.class);
		directory.transition(token,id,new BranchDirectory.Transition(1L,"ACTIVE","Ready"));
		db.sql("INSERT INTO organization.branch_obligations(branch_id,kind,reference) VALUES (?,'ACCOUNT',?)")
				.params(id,UUID.randomUUID()).update();
		when(staff.resolve(token)).thenReturn(new StaffAccess.Access(bm,"BM1","BM",id));
		closure.request(token,id,new BranchClosure.Action(2L,"Consolidation",null));
		var request = db.sql("SELECT id FROM organization.branch_closures WHERE branch_id=?")
				.param(id).query(UUID.class).single();
		when(staff.resolve(token)).thenReturn(operations);
		closure.decide(token,id,"approve",new BranchClosure.Action(3L,"Transfer work",request));
		var close = new BranchClosure.Action(4L,"Complete",request);
		assertThatThrownBy(() -> closure.close(token,id,close)).isInstanceOf(ResponseStatusException.class);
		db.sql("UPDATE organization.branch_obligations SET resolved_at=now() WHERE branch_id=?").param(id).update();
		closure.close(token,id,close);
		assertThat(branches.lock(id,5L).status()).isEqualTo("CLOSED");
		assertThat(branches.lock(id,5L).manager()).isNull();
		assertThat(db.sql("SELECT count(*) FROM organization.branch_status_history WHERE branch_id=?")
				.param(id).query(Long.class).single()).isEqualTo(4L);
	}
}
