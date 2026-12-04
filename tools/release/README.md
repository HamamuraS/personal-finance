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
