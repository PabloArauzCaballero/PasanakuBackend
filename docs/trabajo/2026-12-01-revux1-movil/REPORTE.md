# Reporte — REV-UX-1 móvil: auditoría UX/UI del ciclo central

> **AVANCE: 11 / 11 — 100 %.**

- Fecha: 2026-12-01/02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME-UX.md](./INFORME-UX.md) · Rama: `claude/mvp-revux1-movil`
- Peldaño de evidencia alcanzado: **VERIFIED_FUNCTIONAL_ONLY + prueba visual en web** sobre lo
  observado (Flutter web perfil contra el simulado y un doble declarado). No es verificación en
  dispositivo ni contra el backend real.
- Resultado: **26 hallazgos** — 3 Bloqueantes, 10 Altas, 9 Medias, 4 Bajas. No se tocó código de producto.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Flutter 3.44.8 instalado | `flutter --version` | PASS: `Flutter 3.44.8 • channel stable … Dart 3.12.2` |
| H1.S1.M2 | Simulado en :4010 | `yarn dev:mock` | PASS: `Simulado OpenAPI escuchando en el puerto 4010` · `1967 ejemplos inyectados · 362 rutas` |
| H1.S1.M3 | App compilada a web contra el simulado | `flutter build web --profile --no-web-resources-cdn --dart-define=API=http://localhost:4010/api/v1 --dart-define=PAGOS_DE_PRUEBA=true` | PASS: `✓ Built build/web` (exit 0) |
| H1.S2.M1 | Capturas alta/ingreso/registro | `node captura.js …` | PASS: `evidencia/alta-*` (4 anchos × 2 temas + scroll) |
| H1.S2.M2 | Capturas crear grupo y unirse | idem | PASS: `evidencia/crear-grupo-*`, `evidencia/unirse-*` |
| H1.S2.M3 | Capturas detalle/sorteo/aportar | idem | PASS: `evidencia/grupo-*`, `evidencia/sorteo-*`, `evidencia/mi-aporte-*`, `evidencia/aportar-*` |
| H1.S2.M4 | Capturas billetera/recarga + error/carga/vacío | idem | PASS: `evidencia/billetera-*`, `evidencia/recargar-*`, `evidencia/grupo-error-*`, `evidencia/grupo-carga-*`, `evidencia/grupos-lista-vacia-*` |
| H1.S2.M5 | Texto 200 %, teclado, formulario | `node pruebas-extra.js` | PASS: `escala html 32px` · `POST /grupos enviados: 1` · `evidencia/texto200-*`, `evidencia/teclado-*` |
| H1.S3.M1 | INFORME-UX.md con 26 hallazgos | chequeo de rutas citadas | PASS: `citadas: 49 faltantes: 0`; `grep -c '^### UX-M-' = 26` |
| H1.S3.M2 | Push de docs y capturas | `git push -u origin claude/mvp-revux1-movil` | PASS: `* [new branch] claude/mvp-revux1-movil` (commit 992289ff, 191 archivos, solo `docs/trabajo/2026-12-01-revux1-movil/`) |
| H1.S3.M3 | Mensaje a la orquestadora (≤25 líneas) | `send_message session_01979NUjuGtxGjtpR6w8PLXu` | PASS: `{"status":"delivered"}` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguna | — | — |

## Evidencia
```text
$ node captura.js … (salida completa en evidencia/salida-lote-capturas.txt)
unirse-enlace-invalido consola-errores: 1 no2xx: 422 POST /grupos/enlace-del-grupo/consultar   ← provocado
grupo-error consola-errores: 1 no2xx: 503 GET /grupos/…/detalle                                  ← provocado
(resto de las 18 pantallas) consola-errores: 0 no2xx: ninguno
```
- 182 capturas PNG en `evidencia/` (claro/oscuro × 360/390/768/1280, scroll a 390, estados).
- `evidencia/arbol-a11y.txt`: árbol de semántica de ingreso, recarga, crear grupo y unirse.
- `evidencia/doble-de-red.js`, `evidencia/captura.js`, `evidencia/pruebas-extra.js`: scripts usados.
- Contrastes calculados con los tokens de `packages/diseno_flutter/lib/tokens/tokens.dart` (fórmula WCAG):
  `ink` sobre g700 1,61 · g600 2,01 · g500 2,83 · o700 3,56 · info 3,79 · g400 4,35.

## No cubierto
- Dispositivo real Android/iOS y lector de pantalla real (TalkBack/VoiceOver).
- KYC con cámara/prueba de vida/subida (plugins nativos), recarga hasta QR y acreditación, retiro,
  MFA con código erróneo, sesión vencida, sin conexión.
- Backend real: todo se observó contra el simulado o contra un doble sintético declarado; los hallazgos
  que dependen de datos (UX-M-10, 11, 12, 20) se reprodujeron con respuestas válidas del contrato pero
  no con datos de un stack real.
- «Cobrar mi turno» (en construcción por EJEC-3).

## Desvíos del plan
- Doble de red sintético (regla 65) para límites, participaciones, detalle, enlace, estado y 422 de
  crear grupo; el código `MONTO_FUERA_DE_RANGO` es inventado para probar el manejo genérico del 422.
- Para compilar: `./gradlew generateOpenApiClients`, `yarn workspace @aportaya/tokens build`, copia de
  tokens a `packages/diseno_flutter/lib/tokens/` y `--no-web-resources-cdn`. Esos generados y los
  `clientes/dart/*` modificados por la generación **no** se commitean (solo `docs/trabajo/2026-12-01-revux1-movil/`).
- Capturas a 768 re-tomadas con 5 s de espera: la primera tanda mostró la apertura de marca
  repetida (quedó como evidencia de UX-M-17).

- Aviso de la orquestadora (cambio de regla: orden por calificación crediticia): se agregó al informe el inventario de menciones a «sorteo» y se marcaron UX-M-09 y UX-M-21 como superadas.

## Riesgos residuales
- Las capturas pesan ~16 MB en la rama de docs.
- Severidades asignadas por esta revisión; la decisión de qué entra al MVP es de negocio.

## Decisiones y ambigüedades
- A1 (simulado sin estado coherente): se resolvió con doble declarado; confirmar con la orquestadora si
  hace falta repetir contra el stack local.
- A2 (escala de severidad): definida en el informe; confirmar con la orquestadora.
- UX-M-04 y UX-M-13 requieren **ampliar contratos** (`DetalleDelGrupo`, `DetalleEnlaceDelGrupo`): es
  decisión de diseño de API para EJEC-3/dueño de `grupos`, no solo de pantalla.

## Procesos que quedan corriendo
Ninguno: el simulado (`:4010`) y el servidor estático (`:8090`) se bajaron al cerrar (`pkill`).
