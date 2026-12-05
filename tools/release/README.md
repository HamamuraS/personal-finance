# Release de punta a punta

`tools/release/release.sh` compila el APK, hace `git push` y despliega el Apps Script, actualizando
**el mismo despliegue** del Web App (la URL no cambia y la app no se entera). El commit va antes y a
mano: el script exige el árbol limpio para desplegar exactamente lo commiteado.

```bash
tools/release/release.sh               # APK + git push + Apps Script
tools/release/release.sh --sin-push    # APK + Apps Script
tools/release/release.sh --solo-apk
tools/release/release.sh --solo-script
```

El APK queda en `dist/finanzas-<fecha>-<commit>.apk` (no versionado). Es el build **debug** firmado
con `debug.keystore`, el mismo con el que se instaló siempre: se instala encima sin desinstalar.

## Google Play (prueba interna)

Si existe `~/.keys/finanzas-upload.properties`, el release también compila el **AAB firmado** con la
clave de subida (`dist/finanzas-<fecha>-<commit>.aab`), que es lo que se sube a Play.

- Clave de subida: `~/.keys/finanzas-upload.jks` (alias `upload`), creada con `keytool`. Sus
  contraseñas, en `~/.keys/finanzas-upload.properties` (`storePassword=` / `keyPassword=`). Nada de
  eso está en el repo. Play firma la app con su propia clave (Play App Signing); si se pierde la de
  subida, se pide un reseteo desde la consola.
- `versionCode` = cantidad de commits de `HEAD` (Play exige que crezca). Un checkout superficial
  (`fetch-depth: 1` en CI) daría 1: ahí hay que traer la historia completa.
- La primera subida de una app nueva es manual en Play Console (Prueba interna → Crear versión).
- La app de Play y el APK debug tienen firmas distintas: pasar de uno al otro pide desinstalar.

Para que la subida a Play también sea automática: [GUIA-PLAY-CUENTA-DE-SERVICIO.md](GUIA-PLAY-CUENTA-DE-SERVICIO.md).

## Configuración (una sola vez)

1. `npm install -g @google/clasp` y `clasp login` (abre el navegador; autorizá con la cuenta dueña
   de la planilla). Las credenciales quedan en `~/.clasprc.json`, fuera del repo.
2. Activar la API de Apps Script en https://script.google.com/home/usersettings.
3. El id del script (no es el de la planilla: el script vive dentro de ella): en el editor de Apps
   Script → ⚙️ Configuración del proyecto → **ID de la secuencia de comandos**. Va en
   `tools/release/apps-script/.clasp.json`:
   ```json
   { "scriptId": "<id>", "rootDir": "." }
   ```
4. `cd tools/release/apps-script && clasp pull` trae el `appsscript.json` (el manifiesto, que sí se
   versiona) y una copia del código desplegado (que no se versiona: se copia de
   `google-apps-script.js` en cada release).

Qué no se versiona y por qué (el repo es público): `.clasp.json` (scriptId) y el id del despliegue,
que es parte de la URL del Web App. El script lo saca de `SCRIPT_URL` en `.env`.

## Otras cosas útiles con clasp

- `clasp tail-logs` — logs de las ejecuciones (triggers de aperturas y del mensaje del día).
- `clasp list-deployments` / `clasp list-versions` — qué versión está publicada.
- Para volver atrás: `clasp update-deployment <id> --versionNumber <n>`.
