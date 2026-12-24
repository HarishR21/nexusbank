package tech.harishr.identity;

import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.FlowStatus;
import org.keycloak.authentication.authenticators.browser.RecoveryAuthnCodesFormAuthenticator;
import org.keycloak.models.credential.RecoveryAuthnCodesCredentialModel;
import redis.clients.jedis.Jedis;
import org.keycloak.models.UserCredentialModel;
import org.keycloak.models.UserModel;
import org.keycloak.models.credential.OTPCredentialModel;

final class CustomerMfa {
    private static final String OTP = OTPCredentialModel.TYPE;
    private static final String DEVICE = "nexus.device";
    private static final String CODES = RecoveryAuthnCodesCredentialModel.TYPE;
    private static final String RECOVERY = "nexus.recovery";
    private static final String REFERENCE = "nexus.branch";
    private static final String REPLACING = "nexus.replacing";

    private CustomerMfa() {}

    static void enroll(AuthenticationFlowContext ctx) {
        requireEnabled(ctx, UserModel.RequiredAction.CONFIGURE_TOTP);
        requireEnabled(ctx, UserModel.RequiredAction.CONFIGURE_RECOVERY_AUTHN_CODES);
        ctx.getUser().addRequiredAction(UserModel.RequiredAction.CONFIGURE_TOTP);
        ctx.getUser().addRequiredAction(UserModel.RequiredAction.CONFIGURE_RECOVERY_AUTHN_CODES);
    }

    private static void requireEnabled(AuthenticationFlowContext ctx, UserModel.RequiredAction action) {
        var provider = ctx.getRealm().getRequiredActionProviderByAlias(action.name());
        if (provider == null || !provider.isEnabled()) {
            throw new IllegalStateException("Missing required action " + action.name());
        }
    }

    private static String device(UserModel user) {
        return user.credentialManager().getStoredCredentialsByTypeStream(OTP)
                .map(c -> c.getId()).findFirst().orElse(null);
    }

    static boolean challenge(AuthenticationFlowContext ctx) {
        var session = ctx.getAuthenticationSession();
        session.removeAuthNote(DEVICE);
        String id = device(ctx.getUser());
        session.removeAuthNote(RECOVERY);
        session.removeAuthNote(REFERENCE);
        if (id == null && ctx.getUser().getFirstAttribute(REPLACING) == null
                && !ctx.getUser().credentialManager().isConfiguredFor(CODES)) return false;
        if (id != null) session.setAuthNote(DEVICE, id);
        session.setAuthNote(REFERENCE, java.util.UUID.randomUUID().toString());
        prompt(ctx, null);
        return true;
    }

    private static void prompt(AuthenticationFlowContext ctx, String error) {
        var form = ctx.form()
                .setAttribute("passwordReset", "nexus-reset-mfa".equals(ctx.getExecution().getAuthenticator()))
                .setAttribute("branchReference", ctx.getAuthenticationSession().getAuthNote(REFERENCE))
                .setAttribute("hasDevice", device(ctx.getUser()) != null)
                .setAttribute("hasCodes", ctx.getUser().credentialManager().isConfiguredFor(CODES));
        if (error == null) {
            ctx.challenge(form.createForm("authenticator.ftl"));
        } else {
            ctx.failureChallenge(AuthenticationFlowError.INVALID_CREDENTIALS,
                    form.setError(error).createForm("authenticator.ftl"));
        }
    }

    private static void replace(AuthenticationFlowContext ctx) {
        var user = ctx.getUser();
        // An abandoned QR screen must never leave an email-only account.
        user.setSingleAttribute(REPLACING, "true");
        enroll(ctx);
        remove(user, OTP);
        ctx.getEvent().clone().event(org.keycloak.events.EventType.REMOVE_TOTP).success();
    }

    // Bind the form to the credential that existed when this tab started MFA.
    static boolean handle(AuthenticationFlowContext ctx) {
        var user = ctx.getUser();
        String id = ctx.getAuthenticationSession().getAuthNote(DEVICE);
        if (!java.util.Objects.equals(id, device(user))) {
            ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS);
            return true;
        }
        var session = ctx.getAuthenticationSession();
        String reference = session.getAuthNote(REFERENCE);
        if (reference == null) {
            if (id != null || user.getFirstAttribute(REPLACING) != null ||
                    user.credentialManager().isConfiguredFor(CODES)) {
                ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS);
                return true;
            }
            return false;
        }
        var fields = ctx.getHttpRequest().getDecodedFormParameters();
        String change = fields.getFirst("change");
        if ("branch".equals(change)) {
            String key = "branch:customers:" + user.getId() + ":" + reference;
            try (var redis = new Jedis("redis", 6379)) {
                if (!"approved".equals(redis.getDel(key))) {
                    prompt(ctx, "No current branch approval for this sign-in.");
                    return true;
                }
            }
            replace(ctx);
            remove(user, CODES);
            ctx.success();
            return true;
        }
        if (session.getAuthNote(RECOVERY) != null || "recover".equals(change)) {
            if (!user.credentialManager().isConfiguredFor(CODES)) {
                ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS);
                return true;
            }
            var recovery = new RecoveryAuthnCodesFormAuthenticator(ctx.getSession());
            if (session.getAuthNote(RECOVERY) == null) {
                session.setAuthNote(RECOVERY, "true");
                recovery.authenticate(ctx);
            } else {
                recovery.action(ctx);
                if (ctx.getStatus() == FlowStatus.SUCCESS) replace(ctx);
            }
            return true;
        }
        String code = fields.getFirst("code");
        if (id == null || code == null || !code.matches("[0-9]{6}") ||
                !user.credentialManager().isValid(new UserCredentialModel(id, OTP, code))) {
            prompt(ctx, "Invalid authenticator code.");
            return true;
        }
        if ("email".equals(change)) {
            user.removeAttribute(REPLACING);
            user.removeRequiredAction(UserModel.RequiredAction.CONFIGURE_RECOVERY_AUTHN_CODES);
            remove(user, CODES);
            remove(user, OTP);
            ctx.getEvent().clone().event(org.keycloak.events.EventType.REMOVE_TOTP).success();
        } else if ("regenerate".equals(change)) {
            requireEnabled(ctx, UserModel.RequiredAction.CONFIGURE_RECOVERY_AUTHN_CODES);
            user.addRequiredAction(UserModel.RequiredAction.CONFIGURE_RECOVERY_AUTHN_CODES);
            ctx.getEvent().detail("mfa_change", "regenerate");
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
