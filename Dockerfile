# Image de l'application : docker compose --profile app up -d --build
# Deux étapes : on compile avec le JDK, on exécute avec le JRE seul (image plus légère).

# ---------- 1. Compilation ----------
FROM eclipse-temurin:21-jdk AS compilation
WORKDIR /projet

# Gradle et les dépendances d'abord : cette couche reste en cache tant que build.gradle ne change pas.
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
RUN ./gradlew dependencies --no-daemon -q > /dev/null

COPY src src
# Les tests tournent dans la CI (ils ont besoin de PostgreSQL) : ici, on construit seulement le jar.
RUN ./gradlew bootJar --no-daemon -q \
    && find build/libs -name '*.jar' ! -name '*-plain.jar' -exec cp {} application.jar \;

# ---------- 2. Exécution ----------
FROM eclipse-temurin:21-jre
WORKDIR /application
# L'application ne tourne pas en root.
RUN useradd --system --no-create-home candidatures
USER candidatures

COPY --from=compilation /projet/application.jar application.jar
COPY docker/demarrage.sh demarrage.sh
EXPOSE 8080
# CMD et non ENTRYPOINT : Heroku lance le CMD de l'image quand heroku.yml ne précise pas de commande
CMD ["sh", "demarrage.sh"]
