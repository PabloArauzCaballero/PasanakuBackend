> **AVANCE: 2 / 2 — 100,0 %.** (filas de esta tanda: `H1.S4.M4` del plan l4l6 y su espejo `H3.S1.M2` del plan dec6-tanda2-b; ambas en HECHO a peldaño TESTED).

# Reporte — dec11 lote5 · anexo L6, fichas M05 a M11

- Fecha: 2026-12-10 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/dec11-lote5-20261210`
- Peldaño de evidencia alcanzado: **TESTED** por ficha (comportamiento observado en pruebas dirigidas, build real y servidor SSR real; sin Playwright ni capturas, por eso no se declara VERIFIED).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| L6.M05 | «Simular pago» solo existe en una compilación de prueba: const de compilación; un release a producción con el define queda bloqueado | `flutter build apk --release` (sin define) + `strings -a libapp.so` | 0 apariciones de «Simular pago» y `/recargas-de-prueba`; control con define: 3 y 2. `evidencia/m05-*.txt` |
| L6.M06 | `gastable` lo calcula `nucleo-financiero` desde el libro; el cliente no resta | `./gradlew :servicios:nucleo-financiero:webTest` + `yarn vitest run` | webTest 162/162, `GastableDelMayorTest` 5/5, vitest 52/52 |
| L6.M07 | validador compara orígenes resueltos | `yarn vitest run` (dec6) | verde |
| L6.M08 | SSR con cabeceras y proxy con timeout | `node dist/web/server/server.mjs` + `curl` | cabeceras presentes; 504 a los 15 s con gateway colgado. `evidencia/m08-curl-ssr-local.txt` |
| L6.M09 | exportaciones: apagadas por omisión; la del personal interno la arma `identidad` con permiso propio y rastro por persona | `webTest` + `integrationTest` identidad, `yarn ng test` backoffice | 214/214, 4/4, 1776 verdes. `evidencia/m09-*.txt` |
| L6.M10 | rastro de lectura en el servidor dueño | `integrationTest` identidad (`CU134*`, `CU08Listado*`) y aportes (`AutorizacionNegativaTest`) | 30/30 y 4/4 |
| L6.M11 | clave de idempotencia atada al intento de negocio | `yarn ng test` backoffice | 615/615 en nucleo+operación; suite completa 1776 |

## A medias
ninguna.

## Pendiente
ninguna (las dos filas están en HECHO).

## Evidencia
`docs/trabajo/2026-12-10-dec11-lote5/evidencia/` (m05-*, m06-*, m08-*, m09-*, m10-*, m11-*, gates-generadores.txt).

## No cubierto
- Playwright (e2e) y capturas por viewport/tema de los cambios visuales (botón «Exportar personal (CSV)», listados sin exportar): no corridos; el cambio visual queda en `VERIFIED_FUNCTIONAL_ONLY` como mucho.
- `curl -I` contra TEST: no hecho porque el cambio aún no está desplegado; se probó contra el `server.mjs` construido localmente.
- iOS (`flutter build ipa`): no hay macOS aquí; el guardia de configuración es Dart puro y está probado, el binario Android se inspeccionó.
- Descarga en navegador de expedientes, bandejas de cumplimiento y bitácora: quedan sin descarga hasta que su servicio dueño publique una exportación propia.

## Desvíos del plan
Ninguno: la tanda no tenía plan propio.

## Riesgos residuales
- Las pruebas Flutter ahora exigen `--dart-define=PAGOS_DE_PRUEBA=true` (ajustado en `apps/movil/package.json`, `test_capturas.sh` y `ci.yml`); correr `flutter test` a pelo falla las pruebas que ejercitan el camino de prueba.
- `hostsDeProduccion` en `configuracion.dart` fija `api.aportaya.bo` (el host de producción que ya usa `ci.yml`).

## Decisiones y ambigüedades
- Supuesto a confirmar con Pablo: `USUARIOS_INTERNOS_EXPORTAR` (nivel ALTO) otorgado a ADMIN_PLATAFORMA, INTERNAL_IDENTITY_ADMIN y SUPER_ADMIN, los mismos que pueden leer; sembrado desde `infra/seeders/minimos/10-roles-y-permisos.json`.
- Supuesto a confirmar con Pablo: el archivo exportado no lleva correo ni teléfono (respuesta mínima).
- Supuesto a confirmar con Pablo: `ap-listado` queda sin exportar por omisión; se encendió en los listados de sistemas/estado/tablero y en cierres y conciliaciones (sin datos de personas).
