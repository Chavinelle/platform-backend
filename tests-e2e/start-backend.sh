#!/usr/bin/env bash
# Lance le backend pour les tests de bout en bout, sur le schéma de test « platform_verif » (port 8099).
# Le schéma de travail « platform » n'est jamais touché : Flyway crée et migre « platform_verif » séparément.
#
#   ./start-backend.sh            limite des routes /auth à 1000/min (toute la suite peut tourner d'affilée)
#   ./start-backend.sh --strict   limite réelle (20/min) : pour vérifier la limite de débit (test_10)
#
# Prérequis : Java 21, Maven, PostgreSQL en local, et src/main/resources/application-local.properties
# (mot de passe de la base, secret JWT) ou les variables d'environnement équivalentes.
set -euo pipefail

HERE="$(cd "$(dirname "$0")" && pwd)"
BACKEND="$(dirname "$HERE")"
OUT="$HERE/out"
LIMIT=1000
[ "${1:-}" = "--strict" ] && LIMIT=20
mkdir -p "$OUT"
cd "$BACKEND"

# un backend de test déjà lancé occuperait le port : les tests parleraient à l'ancien, avec un autre journal
if (exec 3<>/dev/tcp/127.0.0.1/8099) 2>/dev/null; then
  echo "Le port 8099 est déjà utilisé (backend de test déjà lancé ?). Arrêtez-le d'abord (Ctrl+C dans son terminal)." >&2
  exit 1
fi

echo "Compilation…"
mvn ${MVN_OPTS:--q} compiler:compile
mvn ${MVN_OPTS:--q} dependency:build-classpath -Dmdep.outputFile="$OUT/classpath.txt"
# copie simple des ressources (le filtrage Maven échoue sur application.properties encodé en ISO-8859-1)
rm -rf "$OUT/classes"
cp -r target/classes "$OUT/classes"
cp -r src/main/resources/. "$OUT/classes/"

# super administrateur de test : identifiants aléatoires, conservés dans out/superadmin.txt (ignoré par git).
# Il n'est créé que si le schéma de test n'a encore aucun super administrateur.
if [ ! -f "$OUT/superadmin.txt" ]; then
  python -c "import secrets; print('superadmin.e2e@verif.test', 'Sa' + secrets.token_hex(8) + '9')" > "$OUT/superadmin.txt"
fi
read -r SA_MAIL SA_PWD < <(tr -d '\r' < "$OUT/superadmin.txt")
echo "$LIMIT" > "$OUT/auth_limit"

SEP=":"
CLASSES="$OUT/classes"
UPLOADS="$OUT/uploads"
case "$(uname -s)" in
  MINGW*|MSYS*|CYGWIN*)
    # Java sous Windows ne comprend pas les chemins de Git Bash (/c/Users/…)
    SEP=";"
    CLASSES="$(cygpath -w "$CLASSES")"
    UPLOADS="$(cygpath -w "$UPLOADS")"
    ;;
esac

echo "Backend de test sur http://localhost:8099/app (schéma platform_verif, limite /auth : $LIMIT/min)."
echo "Journal : $OUT/backend.log — arrêt : Ctrl+C."
SUPERADMIN_EMAIL="$SA_MAIL" SUPERADMIN_PASSWORD="$SA_PWD" exec java -cp "${CLASSES}${SEP}$(cat "$OUT/classpath.txt")" \
  platform.PlatformBackend \
  --server.port=8099 \
  --spring.flyway.schemas=platform_verif \
  --spring.flyway.default-schema=platform_verif \
  --spring.jpa.properties.hibernate.default_schema=platform_verif \
  --platform.storage.upload-dir="$UPLOADS" \
  --platform.auth.dev-mode=true \
  --platform.security.auth-rate-limit-per-minute="$LIMIT" \
  > "$OUT/backend.log" 2>&1
