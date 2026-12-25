package tech.harishr.nexusbank.core.staffing;

import tech.harishr.nexusbank.core.approval.WorkflowTasks;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tech.harishr.nexusbank.core.identity.StaffAccess;

@RestController
@Profile("employee")
@Transactional
@RequestMapping("/internal/v1/staff")
class StaffRequests {
	private final JdbcClient db;
	private final StaffAccess staff;
	private final Appointments appointments;

	private final WorkflowTasks workflows;

	StaffRequests(JdbcClient db, StaffAccess staff, Appointments appointments, WorkflowTasks workflows) {
		this.workflows = workflows;
		this.appointments = appointments;
		this.db = db;
		this.staff = staff;
	}

	record Application(@NotBlank @Size(max=80) String firstName, @NotBlank @Size(max=80) String lastName,
			@NotBlank @Email @Size(max=254) String email, @NotNull @Pattern(regexp="[+]?[0-9]{10,15}") String mobile,
			@NotBlank @Size(max=100) String designation, @NotNull LocalDate joiningDate, @NotBlank String role) {}

	static boolean allowed(String manager, String role) {
		return switch (manager) {
			case "BM" -> Set.of("BO","TELLER").contains(role);
			case "OM" -> Set.of("OM","BM","AUDITOR","RISK_ANALYST").contains(role);
			default -> false;
		};
	}

	static UUID scope(StaffAccess.Access actor) {
		if ("OM".equals(actor.role())) {
			return null;
		}
		if ("BM".equals(actor.role()) && actor.branchId() != null) {
			return actor.branchId();
		}
		throw new ResponseStatusException(HttpStatus.FORBIDDEN);
	}

	static ResponseStatusException conflict() {
		return new ResponseStatusException(HttpStatus.CONFLICT);
	}

	static void checkBranch(JdbcClient db, UUID branch, UUID manager) {
		db.sql("""
				SELECT b.id FROM organization.branches b JOIN organization.employee_assignments a ON a.branch_id=b.id
				WHERE b.id=? AND b.status IN ('DRAFT','ACTIVE') AND a.manager AND a.ended_at IS NULL
				AND a.employee_id=? FOR UPDATE OF b
				""").params(branch, manager).query(UUID.class).optional().orElseThrow(StaffRequests::conflict);
	}

	@PostMapping("/requests")
	Map<String,UUID> submit(@AuthenticationPrincipal Jwt token, @Valid @RequestBody Application input) {
		var actor = staff.resolve(token);
		var branch = scope(actor);
		if (!allowed(actor.role(), input.role())) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		if (branch != null) {
			checkBranch(db, branch, actor.id());
		}
		var email = input.email().toLowerCase(Locale.ROOT);
		var id = db.sql("""
				INSERT INTO organization.staff_requests(submitted_by,branch_id,role_code,first_name,last_name,
				email,mobile,designation,joining_date)
				SELECT ?,?,?,?,?,?,?,?,? WHERE NOT EXISTS (SELECT FROM organization.employees WHERE lower(email)=?)
				ON CONFLICT DO NOTHING RETURNING id
				""").params(actor.id(), branch, input.role(), input.firstName().strip(), input.lastName().strip(),
				email, input.mobile(), input.designation().strip(), input.joiningDate(), email)
				.query(UUID.class).optional().orElseThrow(StaffRequests::conflict);
		if (Appointments.direct(input.role())) {
			appointments.process(id, actor.id(), new Appointments.Decision(true, "Direct OM appointment"));
		} else {
			workflows.open(id);
		}
		return Map.of("id", id);
	}

	@GetMapping("/requests")
	List<Map<String,Object>> requests(@AuthenticationPrincipal Jwt token) {
		var branch = scope(staff.resolve(token));
		return db.sql("""
				SELECT r.*,b.branch_code,e.employee_number,i.activation_status FROM organization.staff_requests r
				LEFT JOIN organization.branches b ON b.id=r.branch_id
				LEFT JOIN organization.employees e ON e.approval_id=r.id
				LEFT JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE (?::uuid IS NULL OR r.branch_id=?) ORDER BY (r.status='PENDING') DESC,r.submitted_at DESC
				""").params(branch,branch).query().listOfRows();
	}
}
