# Plan — REVUX-2: revisión UX/UI del portal admin (ciclo central)

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend (solo `docs/trabajo/2026-12-01-revux2-portal/`) · Predecesor: ninguno
- Rama: `claude/mvp-revux2-portal` (base `dev` @ da44e755). Sin PR, sin merge.
- Resultado observable: la sesión EJEC-4 y la orquestadora reciben un `INFORME-UX.md` con hallazgos priorizados (UX-P-NN), cada uno con captura en `evidencia/`, regla violada y corrección concreta.
- Kill-test: un hallazgo sin captura o sin corrección concreta, o una pantalla del alcance sin capturar en 390/768/1440 → el informe no está hecho.

## Alcance
- IN (solo lectura del producto): `/ingreso`, shell/menú, `/cumplimiento/verificaciones` (+detalle), `/postulaciones-organizador`, `/admisiones`, `/grupos` (+detalle), `/operacion/custodia`, `/operacion/cierres-diarios`, `/operacion/desembolsos`, `/operacion/retiros`, `/tablero/financiero`.
- OUT: cualquier cambio de código de producto; pantallas fuera de la lista; app móvil y sitio.
- Entorno: `ng serve` + mock Prism del contrato (`@aportaya/simulado`, :4010) vía `proxy.e2e.json`; sesión de prueba con `e2e/apoyo/sesion-e2e.ts` (doble declarado: token con forma JWT sin firma). Estados vacío/error simulados con `page.route` (doble, regla 65).
- Ambigüedades: el mock devuelve ejemplos fijos de Prism → los datos son sintéticos; un hallazgo sobre datos (no sobre UI) se marca como "depende del mock".

## H1 — Informe UX del portal admin
**CA:** Dado el portal en `dev`, cuando EJEC-4 lee el informe, entonces cada pantalla del alcance tiene veredicto y cada hallazgo tiene ID, severidad, captura, regla y corrección.
**DoD:** `ls evidencia/*.png | wc -l` ≥ 60 · salida del e2e de accesibilidad pegada · INFORME-UX.md y REPORTE.md en disco · push a la rama.
**Estado:** EN CURSO

### H1.S1 — Entorno y evidencia
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Instalar dependencias y levantar mock + ng serve | `/tablero` responde 200 | `curl -so /dev/null -w '%{http_code}' :4300/tablero` → 200 | HECHO |
| H1.S1.M2 | Correr `e2e/accesibilidad.e2e.ts` | salida literal guardada | `yarn playwright test e2e/accesibilidad.e2e.ts` → salida en `evidencia/a11y-e2e.txt` | HECHO |
| H1.S1.M3 | Capturas 390/768/1440 × claro/oscuro × pantallas | PNG por combinación | `ls evidencia/*.png \| wc -l` ≥ 60 | HECHO |
| H1.S1.M4 | Capturas de estados vacío y error (doble de red) | PNG vacío+error por pantalla de lista | `ls evidencia/*-vacio-* evidencia/*-error-*` | HECHO |
| H1.S1.M5 | Barrido axe por pantalla con sesión | JSON de violaciones por pantalla | `evidencia/axe-por-pantalla.json` existe | HECHO |

### H1.S2 — Análisis y entrega
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Mirar capturas y leer plantillas; redactar INFORME-UX.md | cada hallazgo con ID/severidad/captura/regla/corrección | `grep -c '^### UX-P-' INFORME-UX.md` > 0 | HECHO |
| H1.S2.M2 | REPORTE.md con avance primero | primera línea `> **AVANCE:` | `head -1 REPORTE.md` | HECHO |
| H1.S2.M3 | Commit + push a `claude/mvp-revux2-portal` | rama remota con el commit | `git ls-remote origin claude/mvp-revux2-portal` | TODO |
| H1.S2.M4 | Resumen ≤25 líneas a la orquestadora | send_message entregado | resultado del tool | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Mock Prism con un solo ejemplo por endpoint | no se ven listas largas/paginación real | se declara en "No cubierto"; el comportamiento de paginación se lee del código |
| Stack local sin Docker | no se ve persistencia real | fuera de alcance (revisión visual), declarado |
