# Этап 1: сборка jar через Maven
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn -q dependency:go-offline
COPY src ./src
RUN mvn -q package -DskipTests

# Этап 2: запуск на JRE 21
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
# Корневой сертификат Минцифры: без него Java не доверяет серверам GigaChat (PKIX path building failed).
# Добавляем его в хранилище доверенных сертификатов JRE; проверку SSL в коде не отключаем.
COPY certs/russian_trusted_root_ca_pem.crt /tmp/russian_trusted_root_ca_pem.crt
RUN keytool -importcert -cacerts -storepass changeit -noprompt \
        -alias russian_trusted_root -file /tmp/russian_trusted_root_ca_pem.crt \
    && rm /tmp/russian_trusted_root_ca_pem.crt
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
