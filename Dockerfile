FROM maven:3.9-eclipse-temurin-17 AS build

WORKDIR /workspace

COPY pom.xml .

RUN mkdir -p /root/.m2 && \
    printf '%s\n' \
    '<settings>' \
    '  <proxies>' \
    '    <proxy>' \
    '      <id>corporate-proxy</id>' \
    '      <active>true</active>' \
    '      <protocol>http</protocol>' \
    '      <host>192.168.2.8</host>' \
    '      <port>3128</port>' \
    '    </proxy>' \
    '  </proxies>' \
    '</settings>' \
    > /root/.m2/settings.xml

RUN mvn -q -DskipTests dependency:go-offline || true

COPY src ./src

RUN mvn -q -DskipTests package

FROM eclipse-temurin:17-jre

WORKDIR /app

COPY --from=build /workspace/target/*.jar app.jar

EXPOSE 8080

ENTRYPOINT ["java","-jar","/app/app.jar"]