# Reporte — Recarga de saldo simulada de punta a punta, con puertos y adaptadores

> **AVANCE: 6 / 55 — 10,9 %.** Implementación 2026-12-08: H1.S1.M1–M4 y H2.S2.M1 HECHO (+ H0.S1.M1 previa); 6 DESCARTADO (superadas por CORR-A; confirmar con Pablo); 43 siguen TODO por falta de Docker/Testcontainers y Flutter en el entorno. Peldaño: `TESTED` para el dominio nuevo (no enchufado aún a `CU10RecargarSaldo`).

- Fecha: 2026-10-24 · Plan: [PLAN.md](./PLAN.md) · Inventario: [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md) · Rama: `claude/plan-recarga-simulada-hexagonal` (desde `dev` 46d285dd)
- Peldaño de evidencia alcanzado: `DISCOVERED` para el código (triage contra `origin/dev` efe586a58); H0.S1.M1 es documental y tiene su salida en `evidencia/h0-m1.txt`. Hay hallazgos citados con ruta, que vienen de cuatro agentes de planificación de solo lectura. No se escribió código ni se corrió ninguna prueba.

## Cierre 2026-12-08 (sesión autónoma, rama `claude/cierre-recarga-simulada-20261208`)

| ID | Resultado | Evidencia |
|---|---|---|
| H0.S1.M1 | HECHO | `evidencia/h0-m1.txt` |
| H2.S2.M3, H4.S3.M1, H4.S3.M2, H6.S3.M1, H6.S3.M2, H6.S3.M3 | DESCARTADO: superada por `2026-12-04-corr-a-recarga-cuenta`; confirmar con Pablo | Fila de cada una en PLAN.md |
| Las otras 48 | TODO | «Triage 2026-12-08» en PLAN.md |

- **Bloqueo de entorno (clase `ENVIRONMENT`, no se maquilla como PASS):** `generateJooq` exige PostgreSQL en 5433, no hay Docker ni Flutter. `evidencia/gradle-sin-bd.txt`. Qué lo destraba: una sesión con base y Docker.
- **DECISION_REQUIRED:** ¿U2 sigue vigente (consulta automática al banco, QA paga desde el backoffice) o vale la simulación desde la app de CORR-A? Contradice «Pagar desde la app: no». A Pablo/Justin.
- **No cubierto:** nada de H1–H8 salvo la enmienda. No se ejecutó ninguna prueba de código en esta sesión.
- **Desvío:** se renumeraron `H0.M1`→`H0.S1.M1` y `H8.M1–M4`→`H8.S1.M1–M4` para que `plan_status.py` los cuente (el total real es 55, no 50). `generar_boveda.py` regenera archivos ajenos; se revirtieron y solo queda la enmienda al ADR.

## Completado

| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H2.S2.M1 | `ProveedorDeRecargas.emitirCobro` y `consultarEnBanco` por defecto; dobles existentes compilan | `./gradlew :servicios:nucleo-financiero:compileTestJava … --tests *ProveedorDeRecargasPorDefectoTest` | PASS 3/3, exit 0 (`evidencia/h2-s2-m1.txt`) |
| H1.S1.M1–M4 | `EstadoDeRecarga`, `OrdenDeRecarga` (abrir, exigirMismaSolicitud, evaluar), `ConfirmacionDeRecarga` | `./gradlew :servicios:nucleo-financiero:test --tests '*EstadoDeRecargaTest' '*ConfirmacionDeRecargaTest' '*OrdenDeRecargaTest' ArquitecturaTest` | PASS: 4+4+13 y ArquitecturaTest 5/5, exit 0 (`evidencia/h1-dominio.txt`) |
| (plan) | Plan consolidado con 9 hitos y 50 microtareas, cada una con CA y DoD | `ls docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PLAN.md` | El archivo existe (commit 2a581f22) |
| (inventario) | Inventario de unos 87 pendientes heredados, clasificados en las clases a–e, con lo ya resuelto y su evidencia | `ls docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PENDIENTES-HEREDADOS.md` | El archivo existe (commit acd8dea3) |

Estos dos ítems son artefactos de planificación: no cuentan como microtareas del plan.

## A medias

Ninguna. (Las clases de H1 son dominio puro y probado, pero aún no las usa `CU10RecargarSaldo`; eso es H3.S1.M1, TODO.)

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| 43 microtareas (ver PLAN.md) | TODO | Ejecución por la sesión de Pasanaku, que ya recibió el plan el 2026-10-24 |
| H7.S2.M4 | TODO, con riesgo de quedar BLOQUEADO | Red hacia `*.161.97.85.216.sslip.io` desde el entorno de la sesión. Si no se habilita, se cierra contra el doble según la regla 65 |

## Evidencia

- Los hallazgos de partida, con `ruta:línea`, están en la sección «Hallazgos de partida» de [PLAN.md](./PLAN.md).
- La evidencia de cada pendiente heredado y de cada ítem ya resuelto está en [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md).

## No cubierto

- (2026-12-08) Nada de H2–H8 se ejercitó: sin Docker no corre Testcontainers (`integrationTest`/`webTest`), sin Flutter/Dart no corre H5. Se levantó un PostgreSQL local solo para `generateJooq`.
- H1: no se verificó con `integrationTest` ni se enchufó a CU10; `evaluar` no se ejercitó contra el banco simulado real (no existe aún).

- No se ejecutó ninguno de los comandos de DoD del plan. Algunos nombres de tarea (por ejemplo `yarn verificar:compose` y `test:e2e visual-recargas`) siguen el patrón del repo, pero no se verificó que existan. La sesión que ejecute los ajusta y los anota como desvío.
- No se reprodujo el defecto «solo el titular puede confirmar una recarga» (`CU10RecargarSaldo.java:187-188`). Se tomó de la lectura del código.

## Desvíos del plan

- La regla 70.1.2 limita a un subagente. Se lanzaron cuatro en paralelo porque el usuario lo pidió explícitamente. Los cuatro fueron de solo lectura y no tocaron archivos.

## Riesgos residuales

- Los del plan, sección «Riesgos y bloqueos previstos».
- `plan_status.py` subcuenta el avance real del repo, porque no reconoce los IDs `H1.M1`. Ver [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md).

## Decisiones y ambigüedades

- Decisiones U1–U3 del usuario (Justin), registradas en el plan: el QR lo genera el banco con el monto exacto; la confirmación es por consulta automática al banco; lo que no cuadra se trata como problema y no se acredita.
- Supuestos derivados de esas decisiones (quién acredita, pagos vencidos o que exceden el saldo máximo, nada de pagar desde la app, simulación habilitada en TEST, enmienda a ADR-033, cuentas del espejo) y las ambigüedades A1–A3: ver la sección «Decisiones del usuario» del plan. Se confirman con Justin y, en el caso de las cuentas contables, con contabilidad.
