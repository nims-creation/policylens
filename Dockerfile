FROM node:24-bookworm-slim AS ui
WORKDIR /app
COPY frontend/package*.json ./
RUN npm ci
COPY frontend/ .
ENV VITE_PUBLIC_DEMO=true
RUN npm run build

FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY .mvn .mvn
COPY mvnw pom.xml ./
COPY src src
COPY --from=ui /app/dist src/main/resources/static
RUN sh mvnw -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/target/policylens-0.0.1-SNAPSHOT.jar /app/policylens.jar
COPY policies policies
RUN mkdir -p /app/documents && chown 10001:10001 /app/documents
USER 10001:10001
EXPOSE 8081
ENTRYPOINT ["java","-jar","/app/policylens.jar"]
