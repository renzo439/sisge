FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /workspace

COPY pom.xml .

RUN mvn -q \
    -Dhttp.proxyHost=192.168.2.8 \
    -Dhttp.proxyPort=3128 \
    -Dhttps.proxyHost=192.168.2.8 \
    -Dhttps.proxyPort=3128 \
    -DskipTests \
    dependency:go-offline || true

COPY src ./src

RUN mvn -q \
    -Dhttp.proxyHost=192.168.2.8 \
    -Dhttp.proxyPort=3128 \
    -Dhttps.proxyHost=192.168.2.8 \
    -Dhttps.proxyPort=3128 \
    -DskipTests \
    package

FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=build /workspace/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java","-jar","/app/app.jar"]