package tech.harishr.identity;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.models.UserCredentialModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.credential.OTPCredentialModel;

final class CustomerMfa {
    private static final String OTP = OTPCredentialModel.TYPE;
    private static final String DEVICE = "nexus.device";

    private CustomerMfa() {}

    static void enroll(AuthenticationFlowContext ctx) {
        ctx.getUser().addRequiredAction(UserModel.RequiredAction.CONFIGURE_TOTP);
    }

    private static String device(UserModel user) {
        return user.credentialManager().getStoredCredentialsByTypeStream(OTP)
                .map(c -> c.getId()).findFirst().orElse(null);
    }

    static boolean challenge(AuthenticationFlowContext ctx) {
        var session = ctx.getAuthenticationSession();
        session.removeAuthNote(DEVICE);
        String id = device(ctx.getUser());
        if (id == null) return false;
        session.setAuthNote(DEVICE, id);
        ctx.challenge(ctx.form().createForm("authenticator.ftl"));
        return true;
    }

    // Bind the form to the credential that existed when this tab started MFA.
    static boolean handle(AuthenticationFlowContext ctx) {
        var user = ctx.getUser();
        String id = ctx.getAuthenticationSession().getAuthNote(DEVICE);
        if (!java.util.Objects.equals(id, device(user))) {
            ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS);
            return true;
        }
        if (id == null) return false;
        var fields = ctx.getHttpRequest().getDecodedFormParameters();
        String code = fields.getFirst("code");
        if (code == null || !code.matches("[0-9]{6}") ||
                !user.credentialManager().isValid(new UserCredentialModel(id, OTP, code))) {
            ctx.failureChallenge(AuthenticationFlowError.INVALID_CREDENTIALS,
                    ctx.form().setError("Invalid authenticator code.").createForm("authenticator.ftl"));
            return true;
        }
        if ("email".equals(fields.getFirst("change"))) {
            remove(user, OTP);
        }
        ctx.success(OTP);
        return true;
    }

    private static void remove(UserModel user, String type) {
        var manager = user.credentialManager();
        var credentials = manager.getStoredCredentialsByTypeStream(type).toList();
        for (var credential : credentials) {
            if (!manager.removeStoredCredentialById(credential.getId())) {
                throw new IllegalStateException("Credential change failed");
            }
        }
    }
}
