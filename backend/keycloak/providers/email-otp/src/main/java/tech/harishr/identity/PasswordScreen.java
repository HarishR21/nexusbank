package tech.harishr.identity;

import com.nulabinc.zxcvbn.Zxcvbn;
import org.keycloak.Config;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.policy.PasswordPolicyProvider;
import org.keycloak.policy.PasswordPolicyProviderFactory;
import org.keycloak.policy.PolicyError;

/** Offline dictionary and predictable-pattern screening in addition to the realm blocklist. */
public final class PasswordScreen implements PasswordPolicyProviderFactory, PasswordPolicyProvider {
    private static final class Dictionary {
        static final Zxcvbn SCREEN = new Zxcvbn();
    }

    @Override public String getId() { return "nexusScreen"; }
    @Override public String getDisplayName() { return "NexusBank password screening"; }
    @Override public String getConfigType() { return null; }
    @Override public String getDefaultConfigValue() { return null; }
    @Override public boolean isMultiplSupported() { return false; }
    @Override public Object parseConfig(String value) { return Boolean.TRUE; }
    @Override public PasswordPolicyProvider create(KeycloakSession session) { return this; }
    @Override public void init(Config.Scope config) {}
    @Override public void postInit(KeycloakSessionFactory factory) {}
    @Override public void close() {}

    @Override
    public PolicyError validate(RealmModel realm, UserModel user, String password) {
        return validate(user == null ? null : user.getUsername(), password);
    }

    @Override
    public PolicyError validate(String username, String password) {
        // Bound the estimator's work without truncating the credential stored by Keycloak.
        String sample = password.substring(0, Math.min(100, password.length()));
        return Dictionary.SCREEN.measure(sample).getScore() < 3
                ? new PolicyError("invalidPasswordBlacklistedMessage") : null;
    }
}
