# Build
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B package -DskipTests

# Runtime
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /workspace/target/*.jar app.jar

# OpenShift roda o container com um UID arbitrario e GID=0 (root group).
# Garantimos que esse UID arbitrario tenha permissao de escrita no diretorio da app.
RUN chgrp -R 0 /app && chmod -R g=u /app

EXPOSE 8080
USER 1001
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
