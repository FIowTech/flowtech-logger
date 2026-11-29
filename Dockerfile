# Etapa 1: Compilação do projeto
FROM maven:3.9.9-amazoncorretto-21 AS build

WORKDIR /app

# Copia os arquivos do projeto
COPY pom.xml .

COPY src ./src

# Compila e gera o JAR
RUN mvn clean package -DskipTests

# Etapa 2: Execução da aplicação
FROM amazoncorretto:21.0.2

WORKDIR /app

# Copia o JAR gerado na primeira etapa
COPY --from=build /app/target/*.jar app.jar

EXPOSE 9090

ENTRYPOINT ["java", "-jar", "app.jar"]