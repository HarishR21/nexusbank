package tech.harishr.identity;

import jakarta.ws.rs.core.Response;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.keycloak.authentication.AuthenticationFlowContext;
import org.keycloak.authentication.AuthenticationFlowError;
import org.keycloak.authentication.Authenticator;
import org.keycloak.authentication.authenticators.browser.UsernamePasswordForm;
import org.keycloak.authentication.authenticators.browser.UsernamePasswordFormFactory;
import org.keycloak.models.KeycloakSession;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;

public final class ProtectedLogin extends UsernamePasswordFormFactory {
    private static final String CHECK = """
        local function increment(key)
            local count = redis.call('INCR', key)
            if count == 1 then redis.call('EXPIRE', key, ARGV[3]) end
            return count
        end
        if increment(KEYS[1]) > tonumber(ARGV[1]) then return 0 end
        if increment(KEYS[2]) > tonumber(ARGV[2]) then return 0 end
        return 1
        """;

    static String fingerprint(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException unavailable) {
            throw new IllegalStateException(unavailable);
        }
    }

    static boolean allow(AuthenticationFlowContext ctx, boolean reset) {
        String prefix = "attempt:" + ctx.getRealm().getId() + (reset ? ":reset:" : ":login:");
        String name = ctx.getHttpRequest().getDecodedFormParameters().getFirst("username");
        if (name == null || name.length() > 320) return false;
        var keys = List.of(prefix + "ip:" + fingerprint(ctx.getConnection().getRemoteAddr()),
                prefix + "name:" + fingerprint(name.strip().toLowerCase(Locale.ROOT)));
        try (var redis = new Jedis("redis", 6379)) {
            return Long.valueOf(1).equals(redis.eval(CHECK, keys,
                    reset ? List.of("15", "3", "900") : List.of("60", "10", "300")));
        } catch (JedisException unavailable) {
            return false;
        }
    }

    @Override public String getId() { return "nexus-password"; }
    @Override public String getDisplayType() { return "NexusBank limited sign-in"; }

    @Override
    public Authenticator create(KeycloakSession session) {
        return new UsernamePasswordForm(session) {
            @Override
            public void action(AuthenticationFlowContext ctx) {
                if (!ProtectedLogin.allow(ctx, false)) {
                    ctx.getEvent().error("login_rate_limited");
                    var page = ctx.form().setError("Sign-in unavailable. Please try again later.")
                            .createErrorPage(Response.Status.TOO_MANY_REQUESTS);
                    ctx.failure(AuthenticationFlowError.INVALID_CREDENTIALS, page);
                    return;
                }
                super.action(ctx);
            }
        };
    }
}
