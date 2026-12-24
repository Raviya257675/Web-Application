FROM node:22-alpine AS frontend
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci --no-audit --no-fund
COPY frontend/ ./
RUN npm run build

FROM eclipse-temurin:21-jdk AS backend
WORKDIR /src/backend
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml ./
RUN sh ./mvnw -B -q dependency:go-offline
COPY backend/src src
COPY --from=frontend /src/backend/src/main/resources/static src/main/resources/static
RUN sh ./mvnw -B -q package -DskipTests

FROM eclipse-temurin:21-jre
WORKDIR /app
RUN useradd --system --no-create-home hms
COPY --from=backend /src/backend/target/hospital-management-system.jar app.jar
USER hms
ENV TZ=Asia/Colombo
# Sized for a 512 MB container: the heap is only part of what Java uses.
ENV JAVA_OPTS="-XX:+UseSerialGC -Xmx200m -Xss512k -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=48m -XX:TieredStopAtLevel=1"
EXPOSE 8080
CMD ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
