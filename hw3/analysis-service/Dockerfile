FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY --chmod=755 mvnw ./
COPY pom.xml ./
COPY api-gateway/pom.xml api-gateway/
COPY submission-service/pom.xml submission-service/
COPY analysis-service/pom.xml analysis-service/
COPY analysis-service/src/ analysis-service/src/
RUN --mount=type=cache,id=vyshbuild-maven,target=/root/.m2,sharing=locked ./mvnw -B -ntp -pl analysis-service -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /workspace/analysis-service/target/analysis-vyshbuild.service-0.0.1-SNAPSHOT.jar /app/app.jar
USER 10001:10001
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
