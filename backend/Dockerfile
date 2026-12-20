FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /build
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/target/*.jar app.jar
RUN useradd --system --no-create-home sportbuddy
USER sportbuddy

# Imaginea pornește implicit în producție. docker-compose.yml (local) trece explicit pe dev.
# Fără profilul prod, ar rămâne activ profilul dev din application.properties.
ENV SPRING_PROFILES_ACTIVE=prod
# Memorie puțină (planul gratuit Render: 512 MB): heap mic, GC simplu, pornire mai rapidă
ENV JAVA_OPTS="-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -Xss512k -XX:TieredStopAtLevel=1"

EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
