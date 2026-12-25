package tech.harishr.identity;

import java.util.List;

import org.keycloak.authentication.RequiredActionContext;
import org.keycloak.authentication.RequiredActionProvider;
import org.keycloak.authentication.requiredactions.RecoveryAuthnCodesAction;
import org.keycloak.common.util.Time;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.utils.RecoveryAuthnCodesUtils;

// Keep Keycloak's enrollment validation, credential storage and single-use verifier.
public final class CustomerRecoveryCodes extends RecoveryAuthnCodesAction {
    @Override public int order() { return 100; }
    @Override public RequiredActionProvider create(KeycloakSession session) { return this; }

    @Override
    public void requiredActionChallenge(RequiredActionContext context) {
        if (!"customers".equals(context.getRealm().getName())) {
            super.requiredActionChallenge(context);
            return;
        }
        List<String> codes = RecoveryAuthnCodesUtils.generateRawCodes().subList(0, 10);
        String joined = String.join(",", codes);
        String timestamp = Long.toString(Time.currentTimeMillis());
        // The built-in processAction checks these two authentication-session notes on submit.
        var session = context.getAuthenticationSession();
        session.setAuthNote("RecoveryAuthnCodes.generatedRecoveryAuthnCodes", joined);
        session.setAuthNote("RecoveryAuthnCodes.generatedAt", timestamp);
        context.challenge(context.form().setActionUri(context.getActionUrl())
                .setAttribute("codes", codes).setAttribute("joined", joined)
                .setAttribute("timestamp", timestamp).createForm("save-codes.ftl"));
    }

    @Override
    public void processAction(RequiredActionContext context) {
        if ("customers".equals(context.getRealm().getName())
                && !"on".equals(context.getHttpRequest().getDecodedFormParameters().getFirst("confirm"))) {
            requiredActionChallenge(context);
            return;
        }
        super.processAction(context);
    }
}
