package tech.harishr.identity;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.models.UserCredentialModel;
import org.keycloak.models.credential.OTPCredentialModel;

public final class StaffCode extends EmailCode {
    @Override public String getId() { return "nexus-staff"; }
    @Override public String getDisplayType() { return "NexusBank staff TOTP"; }
    @Override public String getHelpText() { return "Require an enrolled staff authenticator."; }

    @Override
    public void authenticate(AuthenticationFlowContext ctx) {
        if (!"employees".equals(ctx.getRealm().getName()) || !ctx.getUser().isEmailVerified()
                || !ctx.getUser().credentialManager().isConfiguredFor(OTPCredentialModel.TYPE)) {
            ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS);
            return;
        }
        ctx.challenge(ctx.form().createForm("staff-code.ftl"));
    }

    @Override
    public void action(AuthenticationFlowContext ctx) {
        var credentials = ctx.getUser().credentialManager();
        var code = ctx.getHttpRequest().getDecodedFormParameters().getFirst("code");
        String type = OTPCredentialModel.TYPE;
        if (code != null && code.matches("[0-9]{6}") && credentials.getStoredCredentialsByTypeStream(type)
                .anyMatch(device -> credentials.isValid(new UserCredentialModel(device.getId(), type, code)))) {
            ctx.getAuthenticationSession().setUserSessionNote("staff_mfa", "totp");
            ctx.getAuthenticationSession().setUserSessionNote("staff_started", Long.toString(System.currentTimeMillis()));
            ctx.success(type);
        } else {
            ctx.failureChallenge(AuthenticationFlowError.INVALID_CREDENTIALS,
                    ctx.form().setError("Invalid authenticator code.").createForm("staff-code.ftl"));
        }
    }
}
