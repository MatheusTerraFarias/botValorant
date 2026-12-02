#!/usr/bin/env bash
# Publica uma versão nova do HavenHub: gera o APK de release e sobe vitrine.apk +
# versao.json para o bucket público "app" do Supabase. O app avisa quem tiver
# versionCode menor. Rodar no Git Bash, de dentro de app-android/:  ./publicar.sh
# Nunca imprime a chave do Supabase: só os códigos HTTP das subidas.
set -euo pipefail

cd "$(dirname "$0")"

ENV_ARQ="../supabase.env"
if [ ! -f "$ENV_ARQ" ]; then
    echo "Falta $ENV_ARQ (com SUPABASE_URL e SUPABASE_KEY)." >&2
    exit 1
fi
# Lê só as duas chaves (sem "source", para um erro no arquivo nunca ecoar a chave).
ler_chave() {
    grep -E "^(export )?$1[[:space:]]*=" "$ENV_ARQ" | head -n1 \
        | sed -E "s/^(export )?$1[[:space:]]*=[[:space:]]*//" | tr -d '\r' \
        | sed -E "s/^[\"']//; s/[\"']$//"
}
SUPABASE_URL="$(ler_chave SUPABASE_URL)"
SUPABASE_KEY="$(ler_chave SUPABASE_KEY)"
if [ -z "${SUPABASE_URL:-}" ] || [ -z "${SUPABASE_KEY:-}" ]; then
    echo "SUPABASE_URL ou SUPABASE_KEY vazio em $ENV_ARQ." >&2
    exit 1
fi
# Aceita supabase.env salvo com fim de linha do Windows.
SUPABASE_URL="${SUPABASE_URL%$'\r'}"
SUPABASE_KEY="${SUPABASE_KEY%$'\r'}"
SUPABASE_URL="${SUPABASE_URL%/}"

export JAVA_HOME="${JAVA_HOME:-/c/Program Files/Android/Android Studio/jbr}"

echo "Gerando o APK de release..."
./gradlew -q :app:assembleRelease

APK="app/build/outputs/apk/release/app-release.apk"
if [ ! -f "$APK" ]; then
    echo "APK não encontrado em $APK (o release está assinado? confira keystore.properties)." >&2
    exit 1
fi

CODIGO=$(sed -n 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*\([0-9][0-9]*\).*/\1/p' app/build.gradle.kts | head -n1)
NOME=$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' app/build.gradle.kts | head -n1)
if [ -z "$CODIGO" ] || [ -z "$NOME" ]; then
    echo "Não achei versionCode/versionName em app/build.gradle.kts." >&2
    exit 1
fi
echo "Versão $NOME (versionCode $CODIGO)"

VERSAO_JSON=$(mktemp)
trap 'rm -f "$VERSAO_JSON"' EXIT
printf '{"versionCode": %s, "versionName": "%s"}\n' "$CODIGO" "$NOME" > "$VERSAO_JSON"

# subir <arquivo local> <nome no bucket> <content-type>
subir() {
    local status
    status=$(curl -s -o /dev/null -w "%{http_code}" -X POST \
        "$SUPABASE_URL/storage/v1/object/app/$2" \
        -H "apikey: $SUPABASE_KEY" \
        -H "Authorization: Bearer $SUPABASE_KEY" \
        -H "Content-Type: $3" \
        -H "x-upsert: true" \
        -H "cache-control: max-age=60" \
        --data-binary "@$1") || status="000"
    echo "$2: HTTP $status"
    case "$status" in
        2??) ;;
        *) return 1 ;;
    esac
}

# APK primeiro: o versao.json só anuncia a versão depois que o APK já está lá.
subir "$APK" "vitrine.apk" "application/vnd.android.package-archive" || { echo "Falhou ao subir o APK." >&2; exit 1; }
subir "$VERSAO_JSON" "versao.json" "application/json" || { echo "Falhou ao subir o versao.json." >&2; exit 1; }

echo "Publicado: HavenHub $NOME."
