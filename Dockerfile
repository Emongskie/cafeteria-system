FROM maven:3.9.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q -DskipTests dependency:go-offline
COPY src ./src
COPY index.html owner.html app.css app.js shop.css shop.js login.html login.css login.js staff-login.html staff-login.css staff-login.js track.html track.css track.js manifest.webmanifest sw.js pwa.js icon.svg splash.css splash.js ./
RUN mvn -q test && mvn -q -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/kapeng-barako-1.0.0.jar app.jar
ENV SPRING_PROFILES_ACTIVE=prod
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java -XX:MaxRAMPercentage=70 -Dserver.port=${PORT:-8080} -jar /app/app.jar"]

