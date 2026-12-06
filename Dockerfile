# ---------- build (compila e roda os testes) ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app

# cache de dependências
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

# código + empacotamento
COPY src ./src
RUN mvn -B clean package

# ---------- runtime ----------
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
