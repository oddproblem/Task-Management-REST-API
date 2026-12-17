# ---- Build Stage ----
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# Cache dependencies separately
COPY pom.xml .
RUN mvn dependency:go-offline -q

# Copy source and build, then unpack the jar: the JVM starts faster from plain jars than from a nested one
COPY src ./src
RUN mvn clean package -DskipTests -q \
    && java -Djarmode=tools -jar target/taskapi-*.jar extract --destination extracted \
    && mv extracted/taskapi-*.jar extracted/app.jar

# ---- Runtime Stage ----
# Java 25 can save loaded and linked classes to a file (an AOT cache), which is most of the work of starting up.
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app

COPY --from=build /app/extracted/ ./

# Small heap and the cheapest compiler settings: this runs on a fraction of one CPU with 512 MB of memory.
ENV JAVA_TOOL_OPTIONS="-XX:+UseSerialGC -XX:TieredStopAtLevel=1 -XX:MaxRAMPercentage=60"

# Start the app once, stop it when it is ready, and keep the cache. No database is contacted here,
# and the values below are placeholders that exist only for this command.
RUN DB_PASSWORD=unused \
    JWT_SECRET=dW51c2VkLXVudXNlZC11bnVzZWQtdW51c2VkLXVudXNlZC11bnVzZWQ= \
    SPRING_JPA_HIBERNATE_DDL_AUTO=none \
    SPRING_JPA_DATABASE_PLATFORM=org.hibernate.dialect.PostgreSQLDialect \
    SPRING_JPA_PROPERTIES_HIBERNATE_BOOT_ALLOW_JDBC_METADATA_ACCESS=false \
    java -XX:AOTCacheOutput=app.aot -Dspring.context.exit=onRefresh -jar app.jar \
    && test -s app.aot

EXPOSE 8080

ENTRYPOINT ["java", "-XX:AOTCache=app.aot", "-jar", "app.jar"]
