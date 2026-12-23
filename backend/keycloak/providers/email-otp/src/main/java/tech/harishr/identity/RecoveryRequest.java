package tech.harishr.identity;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.authenticators.resetcred.ResetCredentialChooseUser;
import org.keycloak.models.utils.FormMessage;

public final class RecoveryRequest extends ResetCredentialChooseUser {
    @Override public String getId() { return "nexus-reset-request"; }
    @Override public String getDisplayType() { return "NexusBank limited recovery"; }

    @Override
    public void action(AuthenticationFlowContext ctx) {
        if (!ProtectedLogin.allow(ctx, true)) {
            ctx.getEvent().error("reset_rate_limited");
            ctx.forkWithSuccessMessage(new FormMessage("emailSentMessage"));
            return;
        }
        super.action(ctx);
    }
}
