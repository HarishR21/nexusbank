package tech.harishr.identity;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;

public final class ResetMfa extends EmailCode {
    @Override public String getId() { return "nexus-reset-mfa"; }
    @Override public String getDisplayType() { return "NexusBank reset verification"; }

    @Override
    public void action(AuthenticationFlowContext ctx) {
        var form = ctx.getHttpRequest().getDecodedFormParameters();
        if (form.containsKey("change") || form.containsKey("enroll")
                || ctx.getAuthenticationSession().getAuthNote("nexus.recovery") != null) {
            ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS);
            return;
        }
        super.action(ctx);
    }
}
