# Guía: que Claude pueda subir versiones a Google Play

Hoy `release.sh` compila el AAB y la subida a Play es manual. Con una **cuenta de servicio** (un
"usuario robot" de Google, gratis) el script sube cada versión solo a la prueba interna, y a ustedes
les llega como actualización de Play Store.

Se hace **una sola vez**. Toma unos 15 minutos. Usá la misma cuenta de Google que es dueña de la
cuenta de Play Console.

---

## Paso 1 — Crear un proyecto en Google Cloud (3 min)

1. Entrá a **https://console.cloud.google.com**.
2. Arriba a la izquierda, en el selector de proyectos, tocá **Proyecto nuevo**.
3. Nombre: por ejemplo `nuestro-fondito-publicacion`. Organización: *Sin organización*. **Crear**.
4. Esperá a que termine y fijate que el selector de arriba muestre ese proyecto.

> No pide tarjeta: esta API es gratuita y no hace falta activar la facturación.

## Paso 2 — Activar la API de Google Play (1 min)

1. Con el proyecto seleccionado, entrá a
   **https://console.cloud.google.com/apis/library/androidpublisher.googleapis.com**.
2. Verificá que diga **Google Play Android Developer API** y tocá **Habilitar**.

## Paso 3 — Crear la cuenta de servicio y su clave (4 min)

1. Entrá a **https://console.cloud.google.com/iam-admin/serviceaccounts** (mismo proyecto).
2. **Crear cuenta de servicio**:
   - Nombre: `publicador-play`. **Crear y continuar**.
   - "Otorga a esta cuenta acceso al proyecto": **no elijas ningún rol**, tocá **Continuar**.
   - **Listo**.
3. En la lista, copiá el **correo** de la cuenta nueva (termina en `.iam.gserviceaccount.com`):
   lo vas a necesitar en el paso 4.
4. Tocá la cuenta → pestaña **Claves** → **Agregar clave → Crear clave nueva → JSON → Crear**.
   Se descarga un archivo `.json`.
5. Movelo y renombralo a:

   ```
   C:\Users\Hama\.keys\play-cuenta-de-servicio.json
   ```

> ⚠️ Ese JSON es una credencial: quien lo tenga puede publicar versiones de tu app. No lo subas a
> ningún lado ni lo mandes por chat. Queda en `.keys`, junto a la clave de firma, fuera del repo.
> Si alguna vez se filtra, se borra desde la misma pestaña **Claves** y se crea otra.

## Paso 4 — Darle permiso en Play Console (3 min)

1. Entrá a **https://play.google.com/console** → menú de la izquierda, a nivel cuenta (no dentro de
   la app): **Usuarios y permisos**.
2. **Invitar a usuarios nuevos**.
3. Correo electrónico: pegá el correo de la cuenta de servicio del paso 3.
4. Pestaña **Permisos de la app** → **Agregar app** → elegí **Nuestro Fondito** → **Aplicar**.
   Marcá solo:
   - **Ver información de la app y descargar informes en bloque (solo lectura)**
   - **Lanzar a segmentos de prueba** (en inglés: *Release apps to testing tracks*)

   Nada de producción ni de permisos de la cuenta: con esto solo puede publicar en pruebas.
5. **Invitar usuario** → **Enviar invitación**. La cuenta de servicio no tiene que aceptar nada.

> Google avisa que los permisos nuevos pueden tardar un rato en hacer efecto (a veces hasta 24 h).
> Si la primera subida falla con un error de permisos, es eso: se reintenta más tarde.

## Paso 5 — Avisarle a Claude

Decile "listo, ya está la cuenta de servicio". Claude va a:

1. Agregar a `release.sh` la subida automática del AAB a la **prueba interna**, usando la API de
   Play con ese JSON.
2. Probarlo con la próxima versión (la que cambia el nombre a "Nuestro Fondito").

Desde ahí el flujo queda: le pedís un cambio → Claude lo hace, lo commitea, despliega el Apps Script
y sube la versión a Play → a los teléfonos les llega la actualización.
