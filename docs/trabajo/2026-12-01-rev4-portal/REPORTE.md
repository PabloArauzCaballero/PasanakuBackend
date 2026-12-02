> **AVANCE: 9 / 10 — 90,0 %.**

# Reporte — Revisión R4 de `claude/mvp-ejec4-portal-ciclo`

- Fecha: 2026-12-02 · Plan: [PLAN.md](./PLAN.md) · Informe: [INFORME.md](./INFORME.md) · Rama: `claude/mvp-rev4-portal` (solo docs, base `origin/dev`)
- Peldaño de esta revisión: gates del backoffice **TESTED** (reproducidos acá); comportamiento de la mesa y de retiros **TESTED contra doble** (reproducción propia); e2e real **BLOCKED**.
- Veredicto global: **FAIL** · Alta 5 · Media 7 · Baja 3 · Bloqueante 0.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Diff vs alcance | `git diff --name-only origin/dev...origin/claude/mvp-ejec4-portal-ciclo` | PASS (todo bajo `apps/backoffice` y su carpeta de docs) |
| H1.S1.M2 | typecheck + lint reproducidos | `yarn typecheck` · `yarn lint` | EXIT 0 · EXIT 0 → `evidencia/r4-typecheck.txt`, `r4-lint.txt` (typecheck EXIT 2 sin clientes generados: `r4-typecheck-sin-clientes-generados.txt`) |
| H1.S1.M3 | unit mesa, test:front, test:a11y | `ng test --include=…entregas…` · `yarn test:front` · `yarn test:a11y` | 29/29 · 1451/1451 · 102/102 → `r4-unit-mesa.txt`, `r4-test-front.txt`, `r4-test-a11y.txt` |
| H1.S1.M4 | e2e doble de la mesa + reproducción propia | `npx playwright test mesa-de-entrega --retries=0` · `… revision-r4 --retries=0` | 3/3 · 2/2 → `r4-e2e-doble.txt`, `r4-reproduccion.txt` |
| H1.S1.M5 | Revisión de código de la mesa | lectura + reproducción | hallazgos R4-01, R4-03, R4-06..R4-09, R4-12 |
| H1.S1.M6 | UX-P-01 por enlace directo | `r4-reproduccion.txt` test 1 | FAIL del producto: no aplicado (R4-02) |
| H1.S1.M7 | 20 capturas miradas | — | lista en INFORME |
| H1.S1.M8 | Revisión de e2e | lectura + salidas del ejecutor | R4-05 |
| H1.S1.M9 | Palabras del reporte vs evidencia | lectura de `REPORTE.md` + `evidencia/*.txt` del ejecutor | R4-04 |

## A medias
### H1.S1.M10 — Push y aviso a la orquestadora
- Qué anda: INFORME, PLAN y REPORTE escritos.
- Qué no anda: al escribir este archivo todavía no se había hecho el push ni el mensaje.
- Qué falta exactamente: commit en `claude/mvp-rev4-portal`, `git push -u origin claude/mvp-rev4-portal`, `send_message` a la orquestadora.
- Dónde quedó: `docs/trabajo/2026-12-01-rev4-portal/`.

## Pendiente
ninguna

## Evidencia
Ver «Salidas literales» del [INFORME](./INFORME.md) y `evidencia/r4-*.txt`.

## No cubierto
- e2e real (A/B/C y recorrido H2): BLOCKED, no reproducible desde el repo (R4-04).
- Lector de pantalla; 133 capturas no miradas; asientos del mayor (la mesa no los genera).

## Desvíos del plan
- Para reproducir los gates hubo que generar artefactos ignorados por git: clientes Angular (Gradle), `packages/tokens` y `packages/simulado` build. No se commitean.
- La reproducción propia se escribió temporalmente en `apps/backoffice/e2e/revision-r4.e2e.ts` y se borró; copia en `evidencia/revision-r4.e2e.ts.txt`. Las capturas del ejecutor que el e2e doble reescribió se restauraron con `git checkout`.
- Dos corridas de Gradle se solaparon unos segundos (70.1.4); ambas EXIT 0.

## Riesgos residuales
- R4-01 y R4-03 dependen del backend `entregas` (comparar emisor/autorizador; lectura de entrega por id).

## Decisiones y ambigüedades
- Severidad de R4-01 en Alta (no Bloqueante): no verifiqué si algún rol sembrado tiene ENTREGA_EJECUTAR y ENTREGA_AUTORIZAR a la vez. Confirmar con Pablo / dueño de `identidad`; si existe, sube a Bloqueante.
- UX-P-03..10 y UX-P-06: no tengo su texto; se juzgó solo por ausencia de rastro en diff y reporte.
