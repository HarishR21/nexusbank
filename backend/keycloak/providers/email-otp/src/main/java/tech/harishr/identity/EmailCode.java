package tech.harishr.identity;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.HashMap;
import org.keycloak.Config;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.AuthenticatorFactory;
import org.keycloak.email.EmailException;
import org.keycloak.email.EmailTemplateProvider;
import org.keycloak.models.AuthenticationExecutionModel;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import org.keycloak.provider.ProviderConfigProperty;
import redis.clients.jedis.Jedis;

public class EmailCode implements Authenticator, AuthenticatorFactory {
    private static final SecureRandom RANDOM = new SecureRandom();
    // One active challenge per identity, bound to this authentication tab.
    private static final String ISSUE = """
        local now = tonumber(redis.call('TIME')[1])
        redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', now-300)
        if redis.call('ZCARD',KEYS[1]) >= 3 or redis.call('EXISTS',KEYS[2]) == 1 then return 0 end
        redis.call('ZADD',KEYS[1],now,ARGV[1])
        redis.call('EXPIRE',KEYS[1],300)
        redis.call('SET',KEYS[2],1,'EX',30)
        redis.call('HSET',KEYS[3],'value',ARGV[2],'remaining',5)
        redis.call('EXPIRE',KEYS[3],300)
        return 1
        """;
    private static final String VERIFY = """
        local expected = redis.call('HGET',KEYS[1],'value')
        if not expected then return 0 end
        if expected == ARGV[1] then redis.call('DEL',KEYS[1]); return 1 end
        if redis.call('HINCRBY',KEYS[1],'remaining',-1) <= 0 then redis.call('DEL',KEYS[1]) end
        return 0
        """;

    private String key(AuthenticationFlowContext ctx) {
        return "otp:" + ctx.getRealm().getId() + ":" + ctx.getUser().getId();
    }

    private String binding(AuthenticationFlowContext ctx) {
        var session = ctx.getAuthenticationSession();
        return session.getParentSession().getId() + ":" + session.getTabId() + ":";
    }

    private void prompt(AuthenticationFlowContext ctx, String error) {
        var form = ctx.form().setAttribute("passwordReset", this instanceof ResetMfa);
        if (error != null) {
            form.setError(error);
        }
        ctx.challenge(form.createForm("code.ftl"));
    }

    @Override
    public void authenticate(AuthenticationFlowContext ctx) {
        if (!ctx.getUser().isEmailVerified() || ctx.getUser().getEmail() == null) {
            ctx.failure(AuthenticationFlowError.INVALID_USER);
            return;
        }
        if (CustomerMfa.challenge(ctx)) return;
        String key = key(ctx);
        String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1000000));
        try (var redis = new Jedis("redis", 6379)) {
            Object issued = redis.eval(ISSUE, List.of(key+":sent",key+":wait",key),
                    List.of(java.util.UUID.randomUUID().toString(), binding(ctx)+code));
            if (!Long.valueOf(1).equals(issued)) {
                prompt(ctx, "Please wait before requesting another code.");
                return;
            }
            // Keycloak enriches this map with locale and theme attributes.
            var attributes = new HashMap<String, Object>();
            attributes.put("code", code);
            ctx.getSession().getProvider(EmailTemplateProvider.class)
                    .setRealm(ctx.getRealm()).setUser(ctx.getUser())
                    .send("codeSubject", "code.ftl", attributes);
            prompt(ctx, null);
        } catch (EmailException | RuntimeException unavailable) {
            // Report the failure type only. Exception messages can include the recipient.
            System.getLogger(EmailCode.class.getName()).log(System.Logger.Level.ERROR,
                    "Email challenge unavailable: " + unavailable.getClass().getSimpleName());
            ctx.failure(AuthenticationFlowError.INTERNAL_ERROR);
        }
    }

    @Override
    public void action(AuthenticationFlowContext ctx) {
        if (CustomerMfa.handle(ctx)) return;
        var fields = ctx.getHttpRequest().getDecodedFormParameters();
        if ("yes".equals(fields.getFirst("resend"))) {
            authenticate(ctx);
            return;
        }
        try (var redis = new Jedis("redis",6379)) {
            Object accepted = redis.eval(VERIFY,List.of(key(ctx)),List.of(binding(ctx)+fields.getFirst("code")));
            if (Long.valueOf(1).equals(accepted)) {
                if ("yes".equals(fields.getFirst("enroll"))) CustomerMfa.enroll(ctx);
                ctx.success();
            } else {
                ctx.getEvent().clone().user(ctx.getUser()).error("invalid_email_challenge");
                prompt(ctx,"Invalid or expired code.");
            }
        } catch (RuntimeException unavailable) {
            // Report the failure type only. Exception messages can include the recipient.
            System.getLogger(EmailCode.class.getName()).log(System.Logger.Level.ERROR,
                    "Email challenge unavailable: " + unavailable.getClass().getSimpleName());
            ctx.failure(AuthenticationFlowError.INTERNAL_ERROR);
        }
    }

    public String getId() { return "nexus-email"; }
    public String getDisplayType() { return "NexusBank customer MFA"; }
    public String getHelpText() { return "Verify the customer's selected second factor."; }
    public String getReferenceCategory() { return null; }
    public boolean isConfigurable() { return false; }
    public boolean isUserSetupAllowed() { return false; }
    public boolean requiresUser() { return true; }
    public boolean configuredFor(KeycloakSession s, RealmModel r, UserModel u) { return true; }
    public void setRequiredActions(KeycloakSession s, RealmModel r, UserModel u) {}
    public AuthenticationExecutionModel.Requirement[] getRequirementChoices() {
        return new AuthenticationExecutionModel.Requirement[]{AuthenticationExecutionModel.Requirement.REQUIRED};
    }
    public List<ProviderConfigProperty> getConfigProperties() { return List.of(); }
    public Authenticator create(KeycloakSession s) { return this; }
    public void init(Config.Scope config) {}
    public void postInit(KeycloakSessionFactory factory) {}
    public void close() {}
}
