FROM maven:3.9-eclipse-temurin-21 AS provider
WORKDIR /build
COPY providers/email-otp/pom.xml providers/email-otp/
COPY providers/email-otp/src providers/email-otp/src
COPY themes themes
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    mvn -B -ntp -f providers/email-otp/pom.xml package

FROM quay.io/keycloak/keycloak:26.6.4
COPY password-blacklists/ /opt/keycloak/data/password-blacklists/
COPY --from=provider /build/providers/email-otp/target/nexusbank-email-1.jar /opt/keycloak/providers/
COPY realms/customers-realm.json /opt/keycloak/data/import/customers-realm.json
COPY realms/employees-realm.json /opt/keycloak/data/import/employees-realm.json
