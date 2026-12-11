# Built from the repository root: docker build -f server/Dockerfile .
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew ./
COPY gradle ./gradle
COPY core ./core
COPY docs/site ./docs/site
COPY server ./server
RUN ./gradlew -p server installDist --no-daemon -q

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /src/server/build/install/voiceconnect-server ./
RUN useradd -r vc && chown -R vc /app
USER vc
ENV JAVA_OPTS="-Xmx350m -Djava.awt.headless=true"
EXPOSE 8080
CMD ["bin/voiceconnect-server"]
