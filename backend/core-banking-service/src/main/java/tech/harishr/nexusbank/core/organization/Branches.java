package tech.harishr.nexusbank.core.organization;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import tech.harishr.nexusbank.core.identity.StaffAccess;

@RestController
@Profile("employee")
@RequestMapping("/internal/v1/branches")
@Transactional
class Branches {
	private final JdbcClient db;
	private final StaffAccess staff;

	Branches(JdbcClient db, StaffAccess staff) {
		this.db = db;
		this.staff = staff;
	}

	StaffAccess.Access operations(Jwt token) {
		var actor = staff.resolve(token);
		if (!actor.permittedActions().contains("MANAGE_BRANCHES")) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN);
		}
		return actor;
	}

	record Details(@NotBlank @Size(max=120) String name, @NotBlank @Size(max=300) String address,
			@NotBlank @Size(max=100) String city, @NotBlank @Size(max=100) String state,
			@NotNull @Pattern(regexp="[0-9]{6}") String postalCode, Long version) {}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	Map<String, UUID> create(@AuthenticationPrincipal Jwt token, @Valid @RequestBody Details details) {
		var actor = operations(token);
		var id = db.sql("""
				INSERT INTO organization.branches(name,address,city,state,postal_code)
				VALUES (?,?,?,?,?) RETURNING id
				""").params(details.name().strip(), details.address().strip(), details.city().strip(),
				details.state().strip(), details.postalCode()).query(UUID.class).single();
		history(id, null, "DRAFT", actor.id(), "Created retail branch");
		return Map.of("id", id);
	}

	@PatchMapping("/{id}")
	void edit(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Details details) {
		operations(token);
		var branch = lock(id, details.version());
		requireOpen(branch);
		db.sql("""
				UPDATE organization.branches SET name=?,address=?,city=?,state=?,postal_code=?,version=version+1
				WHERE id=?
				""").params(details.name().strip(), details.address().strip(), details.city().strip(),
				details.state().strip(), details.postalCode(), id).update();
	}

	record Branch(String status, UUID appointment, UUID manager) {}

	Branch lock(UUID id, Long version) {
		return db.sql("""
				SELECT b.status,a.id AS appointment,a.employee_id AS manager FROM organization.branches b
				LEFT JOIN organization.employee_assignments a ON a.branch_id=b.id AND a.manager AND a.ended_at IS NULL
				WHERE b.id=? AND b.version=? AND b.branch_type='RETAIL_BRANCH' FOR UPDATE OF b
				""").params(id, version).query(Branch.class).optional().orElseThrow(Branches::conflict);
	}

	static void requireOpen(Branch branch) {
		if (List.of("CLOSING", "CLOSED").contains(branch.status())) {
			throw conflict();
		}
	}

	static ResponseStatusException conflict() {
		return new ResponseStatusException(HttpStatus.CONFLICT);
	}

	void history(UUID id, String from, String to, UUID actor, String reason) {
		db.sql("""
				INSERT INTO organization.branch_status_history(branch_id,previous_status,new_status,changed_by,reason)
				VALUES (?,?,?,?,?)
				""").params(id, from, to, actor, reason).update();
	}

	@GetMapping("/eligible-managers")
	List<Map<String, Object>> candidates(@AuthenticationPrincipal Jwt token) {
		operations(token);
		return db.sql("""
				SELECT e.id,e.employee_number FROM organization.employees e
				JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE e.role_code='BM' AND e.employed AND e.branch_id IS NULL
				AND i.activation_status='ACTIVE' AND i.identity_issuer=? ORDER BY e.employee_number
				""").param(token.getIssuer().toString()).query().listOfRows();
	}

	record Appointment(@NotNull Long version, @NotNull UUID employeeId, UUID expectedAppointment,
			@NotBlank @Size(max=500) String reason) {}

	@PostMapping("/{id}/manager-appointments")
	void appoint(@AuthenticationPrincipal Jwt token, @PathVariable UUID id, @Valid @RequestBody Appointment input) {
		var actor = operations(token);
		var branch = lock(id, input.version());
		requireOpen(branch);
		if (!java.util.Objects.equals(branch.appointment(), input.expectedAppointment())) {
			throw conflict();
		}
		db.sql("""
				SELECT e.id FROM organization.employees e JOIN organization.employee_identities i ON i.employee_id=e.id
				WHERE e.id=? AND e.role_code='BM' AND e.employed AND e.branch_id IS NULL
				AND i.activation_status='ACTIVE' AND i.identity_issuer=? FOR UPDATE OF e,i
				""").params(input.employeeId(), token.getIssuer().toString()).query(UUID.class).optional()
				.orElseThrow(Branches::conflict);
		if (branch.appointment() != null) {
			endAppointment(branch.appointment());
		}
		db.sql("""
				INSERT INTO organization.employee_assignments(branch_id,employee_id,manager,assigned_by,reason)
				VALUES (?,?,true,?,?)
				""").params(id, input.employeeId(), actor.id(), input.reason()).update();
		db.sql("UPDATE organization.branches SET version=version+1 WHERE id=?").param(id).update();
	}

	void endAppointment(UUID appointment) {
		if (db.sql("""
				UPDATE organization.employee_assignments SET ended_at=clock_timestamp()
				WHERE id=? AND ended_at IS NULL
				""").param(appointment).update() != 1) {
			throw conflict();
		}
	}
}
