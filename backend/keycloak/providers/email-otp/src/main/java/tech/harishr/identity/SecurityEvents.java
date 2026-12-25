package tech.harishr.identity;

import java.util.HashMap;
import org.keycloak.Config;
import org.keycloak.email.EmailException;
import org.keycloak.email.EmailTemplateProvider;
import org.keycloak.events.Event;
import org.keycloak.events.EventListenerProvider;
import org.keycloak.events.EventListenerProviderFactory;
import org.keycloak.events.EventStoreProvider;
import org.keycloak.events.EventType;
import org.keycloak.events.admin.AdminEvent;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.KeycloakSessionFactory;
import org.keycloak.models.RealmModel;
import org.keycloak.models.UserModel;
import redis.clients.jedis.Jedis;
import redis.clients.jedis.exceptions.JedisException;
import redis.clients.jedis.params.SetParams;

public final class SecurityEvents implements EventListenerProviderFactory {
    @Override public String getId() { return "nexus-security"; }
    @Override public void init(Config.Scope scope) {}
    @Override public void postInit(KeycloakSessionFactory factory) {}
    @Override public void close() {}

    @Override
    public EventListenerProvider create(KeycloakSession session) {
        return new EventListenerProvider() {
            @Override public void close() {}
            @Override public void onEvent(AdminEvent event, boolean includeRepresentation) {}

            @Override
            public void onEvent(Event event) {
                switch (event.getType()) {
                    case LOGIN, LOGIN_ERROR, LOGOUT, LOGOUT_ERROR, UPDATE_PASSWORD, UPDATE_PASSWORD_ERROR,
                            UPDATE_TOTP, REMOVE_TOTP,
                            UPDATE_CREDENTIAL, UPDATE_CREDENTIAL_ERROR, REMOVE_CREDENTIAL, REMOVE_CREDENTIAL_ERROR,
                            SEND_RESET_PASSWORD, SEND_RESET_PASSWORD_ERROR, RESET_PASSWORD, RESET_PASSWORD_ERROR,
                            USER_DISABLED_BY_TEMPORARY_LOCKOUT, USER_DISABLED_BY_PERMANENT_LOCKOUT -> {}
                    default -> { return; }
                }
                audit(session, event);
                if (event.getUserId() == null || event.getRealmId() == null) return;
                var realm = session.realms().getRealm(event.getRealmId());
                if (realm == null) return;
                var user = session.users().getUserById(realm, event.getUserId());
                if (user == null) return;
                if (event.getType() == EventType.UPDATE_PASSWORD || (event.getType() == EventType.UPDATE_CREDENTIAL
                        && event.getDetails() != null && "password".equals(event.getDetails().get("credential_type")))) {
                    String marker = "nexus.password." + user.getId();
                    if (session.getAttribute(marker) != null) return;
                    session.setAttribute(marker, Boolean.TRUE);
                    // A listener exception alone does not prevent a credential commit.
                    try {
                        session.users().setNotBeforeForUser(realm, user, org.keycloak.common.util.Time.currentTime());
                        session.sessions().removeUserSessions(realm, user);
                        session.sessions().getOfflineUserSessionsStream(realm, user).toList()
                                .forEach(old -> session.sessions().removeOfflineUserSession(realm, old));
                    } catch (RuntimeException failure) {
                        session.getTransactionManager().setRollbackOnly();
                        throw new IllegalStateException("Session invalidation failed");
                    }
                    notifyUser(session, realm, user, "Your password changed. Previous sessions have ended.");
                } else if (event.getType() == EventType.USER_DISABLED_BY_TEMPORARY_LOCKOUT) {
                    notifyUser(session, realm, user, "Repeated failed attempts temporarily locked your sign-in.");
                } else if (event.getType() == EventType.LOGIN) {
                    if ("employees".equals(realm.getName()) && event.getSessionId() != null
                            && session.sessions().getUserSessionsStream(realm, user)
                            .anyMatch(previous -> !previous.getId().equals(event.getSessionId()))) {
                        notifyUser(session, realm, user, "A new staff sign-in replaces your previous portal session.");
                    }
                    if (newSource(event)) {
                        notifyUser(session, realm, user, "Your account was accessed from a new network address.");
                    }
                } else if (event.getType() == EventType.UPDATE_TOTP || event.getType() == EventType.REMOVE_TOTP
                        || event.getType() == EventType.UPDATE_CREDENTIAL || event.getType() == EventType.REMOVE_CREDENTIAL) {
                    String key = "nexus.factor." + user.getId();
                    if (session.getAttribute(key) == null) {
                        session.setAttribute(key, Boolean.TRUE);
                        notifyUser(session, realm, user, "Your sign-in credentials or recovery options changed.");
                    }
                }
            }
        };
    }

    // Never pass through provider details, request parameters, IP addresses or session IDs.
    private static void audit(KeycloakSession session, Event source) {
        var record = new Event();
        record.setId(source.getId());
        record.setTime(source.getTime());
        record.setRealmId(source.getRealmId());
        record.setUserId(source.getUserId());
        record.setType(source.getType());
        if (source.getError() != null) record.setError("denied");
        record.setDetails(new HashMap<>());
        try {
            session.getProvider(EventStoreProvider.class).onEvent(record);
        } catch (RuntimeException unavailable) {
            session.getTransactionManager().setRollbackOnly();
            throw new IllegalStateException("Identity audit unavailable");
        }
    }

    private static boolean newSource(Event event) {
        if (event.getIpAddress() == null) return false;
        String key = "seen:" + event.getRealmId() + ":" + event.getUserId() + ":"
                + ProtectedLogin.fingerprint(event.getIpAddress());
        try (var redis = new Jedis("redis", 6379)) {
            return "OK".equals(redis.set(key, "1", SetParams.setParams().nx().ex(2592000)));
        } catch (JedisException unavailable) {
            return true;
        }
    }

    private static void notifyUser(KeycloakSession session, RealmModel realm, UserModel user, String notice) {
        if (!user.isEmailVerified() || user.getEmail() == null) return;
        var attributes = new HashMap<String, Object>();
        attributes.put("notice", notice);
        try {
            session.getProvider(EmailTemplateProvider.class).setRealm(realm).setUser(user)
                    .send("securitySubject", "security.ftl", attributes);
        } catch (EmailException | RuntimeException unavailable) {
            System.getLogger(SecurityEvents.class.getName()).log(System.Logger.Level.WARNING,
                    "Security notification could not be delivered");
        }
    }
}
