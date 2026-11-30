FROM eclipse-temurin:21-jdk AS build
WORKDIR /build
COPY src ./src
RUN mkdir -p classes && javac --release 21 -encoding UTF-8 -d classes src/main/java/kz/darihana/DarihanaApplication.java && jar --create --file Darihana.jar --main-class kz.darihana.DarihanaApplication -C classes . -C src/main/resources .
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /build/Darihana.jar /app/Darihana.jar
ENV JAVA_TOOL_OPTIONS="-Dfile.encoding=UTF-8"
EXPOSE 10000
CMD ["java", "-jar", "/app/Darihana.jar"]
