FROM eclipse-temurin:26-jdk AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY --chmod=755 mvnw ./
COPY pom.xml ./
COPY api-gateway/pom.xml api-gateway/
COPY orders-service/pom.xml orders-service/
COPY payments-service/pom.xml payments-service/
COPY payments-service/src/ payments-service/src/
RUN --mount=type=cache,id=vyshmarket-maven,target=/root/.m2,sharing=locked ./mvnw -B -ntp -pl payments-service -Dmaven.test.skip=true package

FROM eclipse-temurin:26-jre
WORKDIR /app
RUN apt-get update && apt-get install -y --no-install-recommends curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /workspace/payments-service/target/payments-service-1.0.0.jar /app/app.jar
USER 10001:10001
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
