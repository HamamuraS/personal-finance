#!/usr/bin/env bash
# Release de punta a punta: compila el APK y el AAB, sube el commit, despliega el Apps Script y
# publica el AAB en la prueba interna de Google Play.
#
#   tools/release/release.sh                 todo
#   tools/release/release.sh --sin-script    todo menos el Apps Script (si no cambió)
#   tools/release/release.sh --sin-play      todo menos la subida a Play
#   tools/release/release.sh --sin-push      todo menos el git push
#   tools/release/release.sh --solo-apk      solo compila (APK y AAB)
#   tools/release/release.sh --solo-script   solo despliega el Apps Script
#   (las opciones --sin-* se pueden combinar)
#
# Requisitos (una vez, ver tools/release/README.md):
#   - `clasp login` hecho y la API de Apps Script activada en la cuenta.
#   - tools/release/apps-script/.clasp.json con el scriptId (no se versiona).
#   - .env con SCRIPT_URL: de ahí sale el id del despliegue del Web App, que se actualiza EN EL LUGAR
#     (misma URL, la app no cambia nada).
#
# El commit lo hace quien llama: este script exige el árbol limpio para que lo que se despliega sea
# exactamente lo que quedó commiteado.
set -euo pipefail

RAIZ="$(cd "$(dirname "$0")/../.." && pwd)"
CLASP_DIR="$RAIZ/tools/release/apps-script"
DIST="$RAIZ/dist"
cd "$RAIZ"

hacer_apk=1; hacer_push=1; hacer_script=1; hacer_play=1
for opcion in "$@"; do
  case "$opcion" in
    --sin-push) hacer_push=0 ;;
    --sin-script) hacer_script=0 ;;
    --sin-play) hacer_play=0 ;;
    --solo-apk) hacer_push=0; hacer_script=0; hacer_play=0 ;;
    --solo-script) hacer_apk=0; hacer_push=0; hacer_play=0 ;;
    *) echo "Opción desconocida: $opcion"; exit 2 ;;
  esac
done
AAB=""

paso() { echo; echo "==> $*"; }

# --- Chequeos -----------------------------------------------------------------------------------
if [ -n "$(git status --porcelain)" ]; then
  echo "Hay cambios sin commitear. Commiteá primero: se despliega lo que está en el commit."
  git status --short
  exit 1
fi
RAMA="$(git rev-parse --abbrev-ref HEAD)"
COMMIT="$(git rev-parse --short HEAD)"
VERSION_SCRIPT="$(sed -n 's/^ \* Versión: \([0-9.]*\).*/\1/p' google-apps-script.js | head -1)"
RESUMEN_SCRIPT="$(sed -n 's/^ \* Versión: [0-9.]* (\(.*\)).*/\1/p' google-apps-script.js | head -1)"
echo "Rama $RAMA, commit $COMMIT, Apps Script v$VERSION_SCRIPT"

if [ "$hacer_script" = 1 ]; then
  [ -f "$CLASP_DIR/.clasp.json" ] || { echo "Falta $CLASP_DIR/.clasp.json (ver README)."; exit 1; }
  SCRIPT_URL="$(sed -n 's/^SCRIPT_URL=//p' .env | tr -d '\r"' | head -1)"
  DEPLOYMENT_ID="$(printf '%s' "$SCRIPT_URL" | sed -n 's#.*/macros/s/\([^/]*\)/exec.*#\1#p')"
  [ -n "$DEPLOYMENT_ID" ] || { echo "No pude sacar el id del despliegue de SCRIPT_URL en .env."; exit 1; }
fi

# --- 1. APK -------------------------------------------------------------------------------------
if [ "$hacer_apk" = 1 ]; then
  paso "Compilando el APK (assembleDebug, firmado con debug.keystore)"
  ./gradlew assembleDebug --console=plain -q
  mkdir -p "$DIST"
  APK="$DIST/finanzas-$(git log -1 --format=%cd --date=format:%Y%m%d)-$COMMIT.apk"
  cp app/build/outputs/apk/debug/app-debug.apk "$APK"
  echo "APK: $APK"

  # AAB para Google Play (prueba interna), firmado con la clave de subida de ~/.keys.
  if [ -f "$HOME/.keys/finanzas-upload.properties" ]; then
    paso "Compilando el AAB para Play (bundleRelease, firmado con la clave de subida)"
    ./gradlew bundleRelease --console=plain -q
    AAB="$DIST/finanzas-$(git log -1 --format=%cd --date=format:%Y%m%d)-$COMMIT.aab"
    cp app/build/outputs/bundle/release/app-release.aab "$AAB"
    echo "AAB: $AAB (versionCode $(git rev-list --count HEAD))"
  fi
fi

# --- 2. git push --------------------------------------------------------------------------------
if [ "$hacer_push" = 1 ]; then
  paso "git push origin $RAMA"
  git push origin "$RAMA"
fi

# --- 3. Apps Script -----------------------------------------------------------------------------
if [ "$hacer_script" = 1 ]; then
  paso "Desplegando el Apps Script v$VERSION_SCRIPT"
  cp google-apps-script.js "$CLASP_DIR/Code.js"
  (cd "$CLASP_DIR" && clasp push --force)
  # Nueva versión del proyecto y el despliegue existente apuntando a ella: la URL no cambia.
  DESC="v$VERSION_SCRIPT ($COMMIT) - $RESUMEN_SCRIPT"
  (cd "$CLASP_DIR" && clasp update-deployment "$DEPLOYMENT_ID" --description "${DESC:0:95}")
  rm -f "$CLASP_DIR/Code.js"
fi

# --- 4. Google Play (prueba interna) -----------------------------------------------------------
if [ "$hacer_play" = 1 ] && [ -n "$AAB" ]; then
  if [ -f "$HOME/.keys/play-cuenta-de-servicio.json" ]; then
    paso "Publicando en la prueba interna de Google Play"
    VERSION_APP="$(grep -o 'versionName = "[^"]*"' app/build.gradle.kts | cut -d'"' -f2)"
    node tools/release/subir-a-play.js "$AAB" "$VERSION_APP ($COMMIT)"
  else
    echo "Sin ~/.keys/play-cuenta-de-servicio.json: el AAB hay que subirlo a mano a Play Console."
  fi
fi

paso "Listo"
[ "$hacer_apk" = 1 ] && echo "Instalá: $APK"
exit 0
