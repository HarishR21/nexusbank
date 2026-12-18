FROM eclipse-temurin:25-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY --chmod=755 mvnw .
COPY pom.xml .
COPY api-gateway/pom.xml api-gateway/
COPY core-banking-service/pom.xml core-banking-service/
COPY customer-service/pom.xml customer-service/
COPY notification-service/pom.xml notification-service/
COPY payment-simulator/pom.xml payment-simulator/
RUN ./mvnw -B dependency:go-offline
COPY core-banking-service/src core-banking-service/src
RUN ./mvnw -B -pl core-banking-service -am -DskipTests package

FROM eclipse-temurin:25-jre
# Apply available Ubuntu security updates.
RUN apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get upgrade -y \
    && rm -rf /var/lib/apt/lists/*
WORKDIR /app
COPY --from=build /app/core-banking-service/target/*.jar app.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
