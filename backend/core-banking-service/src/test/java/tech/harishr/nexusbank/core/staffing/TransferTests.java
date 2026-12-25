package tech.harishr.nexusbank.core.staffing;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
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
class TransferTests {
	@Autowired
	private JdbcClient db;
	private final Jwt token = mock(Jwt.class);
	private final StaffAccess staff = mock(StaffAccess.class);
	private Transfers transfers;
	private TransferDecisions decisions;
	private UUID source;
	private UUID destination;
	private UUID sender;
	private UUID receiver;
	private UUID operations;
	private UUID teller;
	private UUID assignment;
	private UUID request;

	private UUID branch() {
		return db.sql("""
				INSERT INTO organization.branches(name,address,city,state,postal_code,status)
				VALUES ('Test','Road','City','State','123456','ACTIVE') RETURNING id
				""").query(UUID.class).single();
	}

	private UUID employee(String role) {
		var id = UUID.randomUUID();
		db.sql("INSERT INTO organization.employees(id,email,role_code,approval_id) VALUES (?,?,?,?)")
				.params(id,id+"@example.invalid",role,UUID.randomUUID()).update();
		db.sql("""
				INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status)
				VALUES (?,?,'https://example.invalid/realms/employees',?,'ACTIVE')
				""").params(UUID.randomUUID(),id,id.toString()).update();
		return id;
	}

	private UUID assign(UUID person, UUID unit, boolean manager) {
		return db.sql("""
				INSERT INTO organization.employee_assignments(employee_id,branch_id,manager,assigned_by,reason)
				VALUES (?,?,?,?,'Initial appointment') RETURNING id
				""").params(person,unit,manager,operations).query(UUID.class).single();
	}

	private void as(UUID actor, UUID unit) {
		when(staff.resolve(token)).thenReturn(new StaffAccess.Access(actor,"test",unit==null ? "OM" : "BM",unit));
	}

	private UUID submit() {
		return transfers.submit(token,teller,new Transfers.Request(assignment,destination,"Coverage")).get("id");
	}

	private String decide(long version, String action, String reason) {
		return decisions.decide(token,request,new TransferDecisions.Decision(version,
				TransferDecisions.Action.valueOf(action),reason)).get("stage");
	}

	private UUID current() {
		return db.sql("SELECT branch_id FROM organization.employees WHERE id=?").param(teller).query(UUID.class).single();
	}

	@BeforeEach
	void setup() {
		transfers = new Transfers(db,staff,org.mockito.Mockito.mock(tech.harishr.nexusbank.core.approval.WorkflowTasks.class));
		decisions = new TransferDecisions(db,staff,org.mockito.Mockito.mock(tech.harishr.nexusbank.core.approval.WorkflowTasks.class));
		source = branch();
		destination = branch();
		operations = employee("OM");
		sender = employee("BM");
		receiver = employee("BM");
		teller = employee("TELLER");
		assign(sender,source,true);
		assign(receiver,destination,true);
		assignment = assign(teller,source,false);
		as(sender,source);
		request = submit();
	}

	@Test
	void finalApprovalMovesOnceAndRevokesTheOriginalSession() {
		db.sql("""
				INSERT INTO organization.portal_sessions(reference,issuer,subject,provider_session)
				VALUES (?,'https://example.invalid/realms/employees',?,'old')
				""").params(UUID.randomUUID(),teller.toString()).update();
		assertThatThrownBy(this::submit).isInstanceOf(ResponseStatusException.class);
		as(operations,null);
		assertThatThrownBy(() -> decide(0,"APPROVE",null)).isInstanceOf(ResponseStatusException.class);
		as(receiver,destination);
		assertThat(decide(0,"APPROVE",null)).isEqualTo("OPERATIONS");
		assertThat(current()).isEqualTo(source);
		as(operations,null);
		assertThat(decide(1,"APPROVE",null)).isEqualTo("EXECUTED");
		assertThat(current()).isEqualTo(destination);
		assertThatThrownBy(() -> decide(1,"APPROVE",null)).isInstanceOf(ResponseStatusException.class);
		assertThat(db.sql("""
				SELECT count(*) FROM organization.employee_assignments old
				JOIN organization.employee_assignments fresh ON fresh.employee_id=old.employee_id
				WHERE old.id=? AND old.ended_at=fresh.started_at AND fresh.ended_at IS NULL
				""").param(assignment).query(Long.class).single()).isOne();
		assertThat(db.sql("SELECT end_reason FROM organization.portal_sessions WHERE subject=?")
				.param(teller.toString()).query(String.class).single()).isEqualTo("ACCESS_CHANGED");
		assertThat(db.sql("SELECT count(*) FROM integration.employee_transfer_outbox WHERE transfer_id=?")
				.param(request).query(Long.class).single()).isOne();
	}

	@Test
	void originalRejectionSurvivesIndependentOverride() {
		as(receiver,destination);
		assertThatThrownBy(() -> decide(0,"REJECT"," ")).isInstanceOf(ResponseStatusException.class);
		assertThat(decide(0,"REJECT","No vacancy")).isEqualTo("DECLINED");
		assertThat(current()).isEqualTo(source);
		as(operations,null);
		assertThatThrownBy(() -> decide(1,"OVERRIDE",null)).isInstanceOf(ResponseStatusException.class);
		assertThat(decide(1,"OVERRIDE","Temporary cover")).isEqualTo("OVERRIDE");
		assertThatThrownBy(() -> decide(2,"APPROVE",null)).isInstanceOf(ResponseStatusException.class);
		as(employee("OM"),null);
		assertThat(decide(2,"APPROVE",null)).isEqualTo("EXECUTED");
		assertThat(transfers.timeline(token,request)).extracting(row -> row.get("action"))
				.containsExactly("SUBMIT","REJECT","OVERRIDE","APPROVE");
	}

	@Test
	void drawerOpenedAfterAcceptanceBlocksExecution() {
		as(receiver,destination);
		decide(0,"APPROVE",null);
		db.sql("""
				INSERT INTO organization.branch_obligations(branch_id,kind,reference,assignment_id)
				VALUES (?,'CASH_SESSION',?,?)
				""").params(source,UUID.randomUUID(),assignment).update();
		as(operations,null);
		assertThat(decide(1,"APPROVE",null)).isEqualTo("FAILED");
		assertThat(current()).isEqualTo(source);
		assertThat(transfers.list(token).getFirst().get("failure_reason")).isEqualTo("CASH_SESSION");
	}

	@Test
	void replacedManagerCannotCarryApprovalForward() {
		as(receiver,destination);
		decide(0,"APPROVE",null);
		db.sql("UPDATE organization.employee_assignments SET ended_at=clock_timestamp() WHERE employee_id=?")
				.param(receiver).update();
		assign(employee("BM"),destination,true);
		as(operations,null);
		assertThat(decide(1,"APPROVE",null)).isEqualTo("FAILED");
		assertThat(current()).isEqualTo(source);
		assertThat(transfers.list(token).getFirst().get("failure_reason")).isEqualTo("MANAGER_CHANGED");
	}

	@Test
	void onlyTheSourceCanCancelAndUnrelatedBranchesSeeNothing() {
		as(employee("BM"),branch());
		assertThat(transfers.list(token)).isEmpty();
		assertThat(transfers.timeline(token,request)).isEmpty();
		assertThatThrownBy(() -> decide(0,"CANCEL","Wrong branch")).isInstanceOf(ResponseStatusException.class);
		as(sender,source);
		assertThat(decide(0,"CANCEL","Cancelled")).isEqualTo("CANCELLED");
		assertThat(current()).isEqualTo(source);
	}
}
