package tech.harishr.nexusbank.core.approval;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import org.flowable.engine.ProcessEngine;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;

import tech.harishr.nexusbank.core.approval.Approvals.Action;
import tech.harishr.nexusbank.core.approval.Approvals.Command;
import tech.harishr.nexusbank.core.identity.StaffAccess;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
		"EMPLOYEE_ISSUER=https://example.invalid/realms/employees",
		"PORTAL_INTERNAL_ISSUER=http://127.0.0.1:1",
		"CUSTOMER_ISSUER=https://example.invalid/realms/customers",
		"CUSTOMER_JWKS=http://127.0.0.1:1/customer-keys",
		"CUSTOMER_SERVICE_URL=http://127.0.0.1:1",
		"spring.security.oauth2.resourceserver.jwt.jwk-set-uri=http://127.0.0.1:1/keys"
})
@ActiveProfiles({"test","identity","employee"})
class ApprovalTests {
	@Autowired private JdbcClient db;
	@Autowired private Approvals approvals;
	@Autowired private WorkflowTasks workflows;
	@Autowired private TransactionTemplate transactions;
	@Autowired private ProcessEngine engine;
	@MockitoBean private StaffAccess staff;

	private Jwt manager() {
		return employee("OM");
	}

	private Jwt employee(String role) {
		var id = UUID.randomUUID();
		var token = Jwt.withTokenValue(id.toString()).header("alg","none").subject(id.toString()).build();
		String number = db.sql("""
				INSERT INTO organization.employees(id,email,role_code,approval_id) VALUES (?,?,?,?)
				RETURNING employee_number
				""").params(id,id+"@example.invalid",role,UUID.randomUUID()).query(String.class).single();
		when(staff.resolve(token)).thenReturn(new StaffAccess.Access(id,number,"OM",null));
		return token;
	}

	private int attempt(Jwt actor, UUID id, Command command) {
		try {
			approvals.act(actor,id,command);
			return 200;
		} catch (ResponseStatusException exception) {
			return exception.getStatusCode().value();
		}
	}

	private List<Integer> race(Jwt first, Jwt second, UUID id, Command command) throws Exception {
		var start = new CyclicBarrier(2);
		try (var pool = Executors.newFixedThreadPool(2)) {
			Callable<Integer> one = () -> {
				start.await(10,TimeUnit.SECONDS);
				return attempt(first,id,command);
			};
			var a = pool.submit(one);
			var b = pool.submit(() -> {
				start.await(10,TimeUnit.SECONDS);
				return attempt(second,id,command);
			});
			return List.of(a.get(20,TimeUnit.SECONDS),b.get(20,TimeUnit.SECONDS));
		}
	}

	private UUID unit() {
		return db.sql("""
				INSERT INTO organization.branches(name,address,city,state,postal_code,status)
				VALUES ('Test','Road','City','State','123456','ACTIVE') RETURNING id
				""").query(UUID.class).single();
	}

	private UUID assign(Jwt person, UUID unit, Jwt om, boolean manager) {
		UUID id = UUID.fromString(person.getSubject());
		db.sql("""
				INSERT INTO organization.employee_identities(id,employee_id,identity_issuer,identity_subject,activation_status)
				VALUES (?,?,'https://example.invalid/realms/employees',?,'ACTIVE')
				""").params(UUID.randomUUID(),id,id.toString()).update();
		when(staff.resolve(person)).thenReturn(new StaffAccess.Access(id,"Test",manager ? "BM" : "TELLER",unit));
		return db.sql("""
				INSERT INTO organization.employee_assignments(employee_id,branch_id,manager,assigned_by,reason)
				VALUES (?,?,?,?,'Initial appointment') RETURNING id
				""").params(id,unit,manager,UUID.fromString(om.getSubject())).query(UUID.class).single();
	}

	@Test
	@org.springframework.transaction.annotation.Transactional
	void destinationApprovalCreatesANewIndependentOperationsTask() {
		var om = manager();
		var sender = employee("BM");
		var receiver = employee("BM");
		var teller = employee("TELLER");
		var source = unit();
		var destination = unit();
		var from = assign(sender,source,om,true);
		var to = assign(receiver,destination,om,true);
		var assignment = assign(teller,source,om,false);
		var reference = db.sql("""
				INSERT INTO organization.employee_transfers(employee_id,source_assignment_id,source_branch_id,
				destination_branch_id,source_manager_assignment,destination_manager_assignment,requested_by,reason)
				VALUES (?,?,?,?,?,?,?,'Coverage') RETURNING id
				""").params(UUID.fromString(teller.getSubject()),assignment,source,destination,from,to,
						UUID.fromString(sender.getSubject())).query(UUID.class).single();
		workflows.open(reference);
		assertThat(approvals.list(sender,Approvals.Queue.PENDING,0)).isEmpty();
		var row = approvals.list(receiver,Approvals.Queue.PENDING,0).getFirst();
		var id = (UUID)row.get("id");
		var first = (String)row.get("task");
		approvals.act(receiver,id,new Command(first,1,Action.CLAIM,null,null));
		approvals.act(receiver,id,new Command(first,1,Action.APPROVE,null,null));
		var next = approvals.list(om,Approvals.Queue.PENDING,0).stream()
				.filter(x -> id.equals(x.get("id"))).findFirst().orElseThrow();
		assertThat(next.get("status")).isEqualTo("PARTIALLY_APPROVED");
		var second = (String)next.get("task");
		assertThat(second).isNotEqualTo(first);
		approvals.act(om,id,new Command(second,1,Action.CLAIM,null,null));
		approvals.act(om,id,new Command(second,1,Action.APPROVE,null,null));
		assertThat(approvals.list(sender,Approvals.Queue.SUBMITTED,0).getFirst().get("execution")).isEqualTo("EXECUTED");
	}

	@Test
	void onlyOneIndependentCheckerCanClaimAndCompleteEvenAfterRollback() throws Exception {
		var maker = manager();
		var first = manager();
		var second = manager();
		var reference = db.sql("""
				INSERT INTO organization.staff_requests(submitted_by,role_code,first_name,last_name,email,
				mobile,designation,joining_date) VALUES (?,'OM','Test','Manager',?,'000','Manager',current_date)
				RETURNING id
				""").params(UUID.fromString(maker.getSubject()),UUID.randomUUID()+"@example.invalid").query(UUID.class).single();
		workflows.open(reference);
		var row = approvals.list(first,Approvals.Queue.PENDING,0).stream()
				.filter(x -> reference.equals(x.get("reference"))).findFirst().orElseThrow();
		var id = (UUID)row.get("id");
		var task = (String)row.get("task");
		var claim = new Command(task,1,Action.CLAIM,null,null);
		var reject = new Command(task,1,Action.REJECT,"Duplicate",null);
		assertThat(attempt(maker,id,claim)).isEqualTo(403);
		assertThat(attempt(maker,id,new Command(task,1,Action.APPROVE,null,null))).isEqualTo(403);
		assertThat(attempt(first,id,reject)).isEqualTo(409);
		assertThat(attempt(first,id,new Command(task,2,Action.CLAIM,null,null))).isEqualTo(409);
		var claims = race(first,second,id,claim);
		assertThat(claims).containsExactlyInAnyOrder(200,409);
		var owner = claims.getFirst()==200 ? first : second;
		assertThat(approvals.detail(owner,id).get("diagram").toString()).contains("reviewTask");
		transactions.executeWithoutResult(tx -> {
			approvals.act(owner,id,reject);
			tx.setRollbackOnly();
		});
		assertThat(engine.getTaskService().createTaskQuery().taskId(task).count()).isOne();
		assertThat(race(owner,owner,id,reject)).containsExactlyInAnyOrder(200,409);
		assertThat(db.sql("SELECT status FROM organization.staff_requests WHERE id=?")
				.param(reference).query(String.class).single()).isEqualTo("REJECTED");
		assertThat(db.sql("SELECT action FROM workflow.events WHERE request_id=? ORDER BY id")
				.param(id).query(String.class).list()).containsExactly("CLAIM","REJECT");
		assertThat(engine.getTaskService().createTaskQuery().taskId(task).count()).isZero();
	}
}
