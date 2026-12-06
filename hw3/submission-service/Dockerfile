FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY --chmod=755 mvnw ./
COPY pom.xml ./
COPY api-gateway/pom.xml api-gateway/
COPY submission-service/pom.xml submission-service/
COPY analysis-service/pom.xml analysis-service/
COPY submission-service/src/ submission-service/src/
RUN --mount=type=cache,id=vyshbuild-maven,target=/root/.m2,sharing=locked ./mvnw -B -ntp -pl submission-service -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN mkdir /app/artifacts && chown 10001:10001 /app/artifacts
COPY --from=build /workspace/submission-service/target/submission-service-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
