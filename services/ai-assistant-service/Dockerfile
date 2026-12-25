FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /workspace
COPY pom.xml ./
COPY services/api-gateway/pom.xml services/api-gateway/pom.xml
COPY services/booking-service/pom.xml services/booking-service/pom.xml
COPY services/config-server/pom.xml services/config-server/pom.xml
COPY services/customer-service/pom.xml services/customer-service/pom.xml
COPY services/discovery-server/pom.xml services/discovery-server/pom.xml
COPY services/event-service/pom.xml services/event-service/pom.xml
COPY services/payment-service/pom.xml services/payment-service/pom.xml
COPY services/ticket-service/pom.xml services/ticket-service/pom.xml
COPY services/notification-service/pom.xml services/notification-service/pom.xml
COPY services/mcp-tool-server/pom.xml services/mcp-tool-server/pom.xml
COPY services/ai-assistant-service/pom.xml services/ai-assistant-service/pom.xml
RUN mvn -B -ntp -pl services/ai-assistant-service -am dependency:go-offline

COPY services/ai-assistant-service/src services/ai-assistant-service/src
RUN mvn -B -ntp -pl services/ai-assistant-service package -DskipTests

FROM eclipse-temurin:21-jre
RUN groupadd -r appgroup && useradd -r -g appgroup appuser
WORKDIR /app
COPY --from=build /workspace/services/ai-assistant-service/target/*.jar app.jar
USER appuser
EXPOSE 8088
ENTRYPOINT ["java", "-jar", "app.jar"]
