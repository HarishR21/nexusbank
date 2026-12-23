package tech.harishr.identity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.keycloak.events.EventStoreProvider;
import org.keycloak.events.EventType;
import org.keycloak.models.ClientSessionContext;
import org.keycloak.models.KeycloakSession;
import org.keycloak.models.ProtocolMapperModel;
import org.keycloak.models.UserSessionModel;
import org.keycloak.protocol.oidc.mappers.AbstractOIDCProtocolMapper;
import org.keycloak.protocol.oidc.mappers.UserInfoTokenMapper;
import org.keycloak.provider.ProviderConfigProperty;
import org.keycloak.representations.IDToken;

public final class RecentDenials extends AbstractOIDCProtocolMapper implements UserInfoTokenMapper {
    @Override public String getId() { return "nexus-recent-denials"; }
    @Override public String getDisplayCategory() { return "NexusBank"; }
    @Override public String getDisplayType() { return "Recent denied sign-ins"; }
    @Override public String getHelpText() { return "UserInfo only, restricted to the current subject."; }
    @Override public List<ProviderConfigProperty> getConfigProperties() { return List.of(); }

    @Override
    protected void setClaim(IDToken token, ProtocolMapperModel model, UserSessionModel userSession,
            KeycloakSession session, ClientSessionContext client) {
        if (!"denials".equals(session.getContext().getRequestHeaders().getHeaderString("X-Nexus-History"))) return;
        long start = Instant.now().minus(30, ChronoUnit.DAYS).toEpochMilli();
        try (var events = session.getProvider(EventStoreProvider.class).createQuery()
                .realm(userSession.getRealm().getId()).user(userSession.getUser().getId())
                .type(EventType.LOGIN_ERROR).fromDate(start).orderByDescTime().maxResults(30).getResultStream()) {
            token.setOtherClaims("denials", events.map(e -> Instant.ofEpochMilli(e.getTime()).toString()).toList());
        }
    }
}
