# Plan — Revisión ultra estricta R4 de `claude/mvp-ejec4-portal-ciclo`

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (solo docs) · Predecesor: `2026-12-01-ejec4-portal-ciclo`
- Resultado observable: la orquestadora tiene un `INFORME.md` con veredicto por ítem (PASS/FAIL/BLOCKED), salida literal y hallazgos R4-NN con severidad, en `claude/mvp-rev4-portal`.
- Kill-test: un ítem del informe sin salida literal ni archivo:línea ⇒ el informe no está hecho.
- Rama revisada: `claude/mvp-ejec4-portal-ciclo` @ `4fb3359c` contra `origin/dev` @ `da44e755`.

## Alcance
- IN: lectura del diff, reproducción de gates (typecheck, lint, unit, a11y, e2e doble), intento de e2e real, inspección de capturas, escritura de INFORME/PLAN/REPORTE.
- OUT: corregir código de producto (prohibido para la revisora).
- Ambigüedades: "backend real" requiere levantar identidad+entregas+aportes+Postgres+Kafka; si no se puede en este contenedor, el ítem queda BLOCKED con lo intentado.

## H1 — Informe de revisión
**CA:** Dado el diff, cuando se reproducen gates y se miran capturas, entonces cada ítem (1)–(8) tiene veredicto con evidencia.
**DoD:** `INFORME.md` escrito + evidencia en `evidencia/` + push a `claude/mvp-rev4-portal`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Diff vs alcance | lista de archivos fuera de alcance = vacía o declarada | `git diff --name-only` pegado | HECHO |
| H1.S1.M2 | Reproducir typecheck/lint | código de salida registrado | salida en `evidencia/` | HECHO |
| H1.S1.M3 | Reproducir unit + a11y de la mesa y suites completas | conteos registrados | salida en `evidencia/` | HECHO |
| H1.S1.M4 | Reproducir e2e doble (mesa) | resultado registrado | salida en `evidencia/` | HECHO |
| H1.S1.M5 | Revisión de código de la mesa (ítem 3, 7) | hallazgos con archivo:línea | INFORME §3 | HECHO |
| H1.S1.M6 | UX-P-01 retiros + enlace directo sin state | veredicto con evidencia | INFORME §4 | HECHO |
| H1.S1.M7 | Mirar ≥20 capturas | lista de capturas miradas + hallazgos | INFORME §5 | HECHO |
| H1.S1.M8 | Revisión e2e (locators, waits, consola/red, etiqueta doble) | veredicto | INFORME §6 | HECHO |
| H1.S1.M9 | Palabras del reporte vs evidencia | veredicto | INFORME §8 | HECHO |
| H1.S1.M10 | Informe + REPORTE + push + aviso a orquestadora | push exitoso | `git push` salida | HECHO |
| H1.S1.M11 | Adenda: revisar `a7cf91f9` (UX-P-01 y decisión de step-up) | veredicto UX-P-01 y step-up con evidencia | `npx playwright test revision-r4b retiro-aprobacion --retries=0` + gates | HECHO |
| H1.S1.M12 | Segunda vuelta: `d3bf31bf` contra cada R4-NN + gates + e2e real D | veredicto por R4 con evidencia | gates `yarn …` · `playwright … -g "D ·"` | HECHO |
| H1.S1.M13 | Adenda `dc5521bc`: residuo R4-02 y nivel límite | página 11 no afirma inexistencia ni envía | `npx playwright test revision-r4b retiro-aprobacion --retries=0` | HECHO |
| H1.S1.M14 | Pasada final `3a87419b`: ensayo en contenedor limpio + R4-17..20 | veredicto APROBADO / CON OBSERVACIONES / CAMBIOS con evidencia | `bash ensayo/levantar.sh` + playwright real + gates | HECHO |

## Notas de ejecución
- H1.S1.M4: además del e2e doble se corrió una reproducción propia (`evidencia/revision-r4.e2e.ts.txt`), borrada del árbol de producto.
- H1.S1.M10 queda A MEDIAS hasta el push y el mensaje a la orquestadora (se actualiza en el REPORTE).
- Desvío: dos `gradlew generarClienteAngular` corrieron a la vez unos segundos (un reintento en background solapó con uno en primer plano): viola 70.1.4; sin efecto en resultados (los dos EXIT 0).
