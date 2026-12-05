#!/usr/bin/env node
/**
 * Sube un AAB a la prueba interna de Google Play con la API de publicación (Android Publisher v3).
 * Sin dependencias: solo Node 18+ (fetch y crypto).
 *
 *   node tools/release/subir-a-play.js <archivo.aab> [nombre de la versión]
 *   node tools/release/subir-a-play.js --chequear      solo prueba la autenticación y el permiso
 *
 * Credencial: la clave JSON de la cuenta de servicio en ~/.keys/play-cuenta-de-servicio.json (ver
 * GUIA-PLAY-CUENTA-DE-SERVICIO.md), o la ruta en PLAY_SERVICE_ACCOUNT_JSON. Nunca se imprime.
 *
 * Flujo de la API: abrir una "edición", subir el bundle, asignarlo al track `internal` y confirmar
 * la edición. Si algo falla antes del commit, la edición se descarta sola y no cambia nada en Play.
 */
"use strict";
const fs = require("fs");
const os = require("os");
const path = require("path");
const crypto = require("crypto");

const PAQUETE = "nuestro.fondito";
const TRACK = "internal";
const API = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/" + PAQUETE;
const UPLOAD = "https://androidpublisher.googleapis.com/upload/androidpublisher/v3/applications/" + PAQUETE;

function credencial() {
  const ruta = process.env.PLAY_SERVICE_ACCOUNT_JSON ||
    path.join(os.homedir(), ".keys", "play-cuenta-de-servicio.json");
  if (!fs.existsSync(ruta)) throw new Error("No existe la clave de la cuenta de servicio: " + ruta);
  return JSON.parse(fs.readFileSync(ruta, "utf8"));
}

const b64url = (buf) => Buffer.from(buf).toString("base64url");

/** Token OAuth de la cuenta de servicio (JWT firmado con su clave privada, RS256). */
async function token(cred) {
  const ahora = Math.floor(Date.now() / 1000);
  const cabecera = b64url(JSON.stringify({ alg: "RS256", typ: "JWT" }));
  const cuerpo = b64url(JSON.stringify({
    iss: cred.client_email,
    scope: "https://www.googleapis.com/auth/androidpublisher",
    aud: cred.token_uri || "https://oauth2.googleapis.com/token",
    iat: ahora,
    exp: ahora + 3600
  }));
  const firma = crypto.createSign("RSA-SHA256").update(cabecera + "." + cuerpo).sign(cred.private_key);
  const resp = await fetch(cred.token_uri || "https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion: cabecera + "." + cuerpo + "." + b64url(firma)
    })
  });
  const json = await resp.json();
  if (!resp.ok) throw new Error("No se pudo obtener el token (" + resp.status + "): " + JSON.stringify(json));
  return json.access_token;
}

async function llamar(tk, metodo, url, opciones = {}) {
  const resp = await fetch(url, {
    method: metodo,
    headers: Object.assign({ Authorization: "Bearer " + tk }, opciones.headers || {}),
    body: opciones.body
  });
  const texto = await resp.text();
  if (!resp.ok) {
    let detalle = texto;
    try { detalle = JSON.parse(texto).error.message; } catch (e) { /* queda el texto */ }
    throw new Error(metodo + " " + url.replace(/^https:\/\/[^/]+/, "") + " -> " + resp.status + ": " + detalle);
  }
  return texto ? JSON.parse(texto) : {};
}

async function main() {
  const args = process.argv.slice(2);
  const cred = credencial();
  const tk = await token(cred);

  if (args[0] === "--chequear") {
    const edicion = await llamar(tk, "POST", API + "/edits");
    const track = await llamar(tk, "GET", API + "/edits/" + edicion.id + "/tracks/" + TRACK);
    await llamar(tk, "DELETE", API + "/edits/" + edicion.id);
    const ultima = (track.releases || []).map((r) => (r.name || "?") + " [" + (r.versionCodes || []).join(",") + "] " + r.status);
    console.log("Acceso a Play OK. Prueba interna: " + (ultima.join(" | ") || "sin versiones"));
    return;
  }

  const aab = args[0];
  if (!aab || !fs.existsSync(aab)) throw new Error("Falta el AAB o no existe: " + aab);
  const nombre = args[1];

  const edicion = await llamar(tk, "POST", API + "/edits");
  console.log("Subiendo " + path.basename(aab) + " (" + (fs.statSync(aab).size / 1048576).toFixed(1) + " MB)...");
  const bundle = await llamar(tk, "POST", UPLOAD + "/edits/" + edicion.id + "/bundles?uploadType=media", {
    headers: { "Content-Type": "application/octet-stream" },
    body: fs.readFileSync(aab)
  });
  const release = { versionCodes: [String(bundle.versionCode)], status: "completed" };
  if (nombre) release.name = nombre;
  await llamar(tk, "PUT", API + "/edits/" + edicion.id + "/tracks/" + TRACK, {
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ track: TRACK, releases: [release] })
  });
  await llamar(tk, "POST", API + "/edits/" + edicion.id + ":commit");
  console.log("Publicado en la prueba interna: versionCode " + bundle.versionCode + (nombre ? " (" + nombre + ")" : ""));
}

main().catch((err) => {
  console.error("Subida a Play falló: " + err.message);
  process.exit(1);
});
