FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY --chmod=755 mvnw .
COPY pom.xml .
COPY libraries/common-web/pom.xml libraries/common-web/
COPY libraries/common-web/src libraries/common-web/src
COPY libraries/common-security/pom.xml libraries/common-security/
COPY libraries/common-security/src libraries/common-security/src
COPY api-gateway/pom.xml api-gateway/
COPY core-banking-service/pom.xml core-banking-service/
COPY customer-service/pom.xml customer-service/
COPY notification-service/pom.xml notification-service/
COPY payment-simulator/pom.xml payment-simulator/
# Share the wrapper and dependency cache between independent service builds.
ARG SERVICE=core-banking-service
COPY ${SERVICE}/src ${SERVICE}/src
RUN --mount=type=cache,target=/root/.m2,sharing=locked \
    ./mvnw -B -ntp -pl "${SERVICE}" -am -Dmaven.test.skip=true package \
    && cp "${SERVICE}"/target/*.jar /app/app.jar

FROM eclipse-temurin:25-jre AS runtime
# Apply available Ubuntu security updates.
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get upgrade -y \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
USER 10001:10001
ENTRYPOINT ["java", "-jar", "app.jar"]

# Jenkins has already verified the reactor. Package that exact JAR.
FROM runtime AS verified
ARG SERVICE
COPY ${SERVICE}/target/*.jar app.jar

# Default target for Compose and independent source builds.
FROM runtime AS application
COPY --from=build /app/app.jar app.jar
