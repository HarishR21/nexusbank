package tech.harishr.nexusbank.core.staffing;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import tech.harishr.nexusbank.core.identity.StaffInvitations;

@Component
@Profile("employee")
class InvitationDelivery {
	private final StaffInvitations invitations;

	InvitationDelivery(StaffInvitations invitations) {
		this.invitations = invitations;
	}

	// A failed delivery leaves the approved employee visible for an explicit retry.
	@TransactionalEventListener
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void send(Appointments.Invitation invitation) {
		invitations.invite(invitation.employee(), invitation.approval(), invitation.approval());
	}
}
