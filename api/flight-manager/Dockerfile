FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY docker-maven-settings.xml /root/.m2/settings.xml
COPY pom.xml ./
RUN mvn -q -B dependency:go-offline
COPY src src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:17-jre
WORKDIR /app
RUN useradd --uid 10001 --create-home --shell /usr/sbin/nologin appuser \
    && chown -R appuser:appuser /app
COPY --from=build --chown=appuser:appuser /app/target/*.jar app.jar
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:MaxRAMPercentage=70 -Xss512k"
ENV PORT=8080
EXPOSE 8080
USER appuser
ENTRYPOINT ["java", "-jar", "app.jar"]
