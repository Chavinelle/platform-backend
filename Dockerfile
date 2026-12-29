# Image du backend pour un hébergeur à base de conteneurs (Render, Railway, Koyeb, VPS...).
# Construction en deux étapes : Maven compile le .jar, puis seule une JRE légère le fait tourner.

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
RUN mvn -q -B dependency:go-offline
COPY src ./src
RUN mvn -q -B -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /opt/app
RUN useradd --system app && mkdir -p /data/uploads && chown app /data/uploads
COPY --from=build /src/target/*.jar app.jar
USER app

# Fichiers déposés : sur une offre gratuite ce dossier est éphémère (vidé à chaque redémarrage)
ENV UPLOAD_DIR=/data/uploads \
    JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -XX:TieredStopAtLevel=1"
EXPOSE 8087
# L'hébergeur impose souvent son port via PORT ; 8087 par défaut
CMD ["sh", "-c", "exec java -Dserver.port=${PORT:-8087} -jar app.jar"]
