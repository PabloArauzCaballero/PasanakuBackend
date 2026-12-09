/**
 * Proxy de `ng serve` para el E2E del portal contra el STACK LOCAL (`playwright.local-env.config.ts`): lee el mapa
 * prefijo → servicio que genera `docs/trabajo/2026-12-01-ejec4-portal-ciclo/ensayo/generar_proxy.py` (ruta en
 * `PORTAL_PROXY_LOCAL`). Sin gateway. Solo destinos 127.0.0.1; no imprime nada.
 */
const archivo = process.env.PORTAL_PROXY_LOCAL ?? "";
if (!archivo)
  throw new Error("PORTAL_PROXY_LOCAL falta (ruta del proxy.json local).");
const mapa = JSON.parse(require("node:fs").readFileSync(archivo, "utf8"));
for (const [k, v] of Object.entries(mapa)) {
  if (!/^http:\/\/127\.0\.0\.1:\d+$/.test(v.target))
    throw new Error(`destino no local en ${k}`);
}
module.exports = mapa;
