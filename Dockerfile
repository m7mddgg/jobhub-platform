# Hosts such as Cloider build from the top of the repository. This builds the API only.
FROM eclipse-temurin:17-jdk AS build
WORKDIR /src
COPY apps/api/.mvn/ .mvn/
COPY apps/api/mvnw apps/api/pom.xml ./
COPY apps/api/src/main/ src/main/
RUN sh ./mvnw --batch-mode --no-transfer-progress -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /opt/jobhub
COPY --from=build /src/target/jobhub-*.jar ./jobhub.jar
ENV SPRING_PROFILES_ACTIVE=prod
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "jobhub.jar"]
