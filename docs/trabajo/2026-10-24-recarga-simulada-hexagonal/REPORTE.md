# Reporte — Recarga de saldo simulada de punta a punta, con puertos y adaptadores

> **AVANCE: 7 / 55 — 12,7 %.** (2026-12-08, verificación fila por fila) 7 HECHO, 18 DESCARTADO, 2 A MEDIAS, 28 TODO. La recarga FUNCIONA en TEST (CORR-A), pero este plan pedía más: falta el asiento en el mayor contable, entre otras cosas. Ver «Verificación 2026-12-08».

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
| (plan) | Plan consolidado con 9 hitos y 50 microtareas, cada una con CA y DoD | `ls docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PLAN.md` | El archivo existe (commit 2a581f22) |
| (inventario) | Inventario de unos 87 pendientes heredados, clasificados en las clases a–e, con lo ya resuelto y su evidencia | `ls docs/trabajo/2026-10-24-recarga-simulada-hexagonal/PENDIENTES-HEREDADOS.md` | El archivo existe (commit acd8dea3) |

Estos dos ítems son artefactos de planificación: no cuentan como microtareas del plan.

## A medias

Ninguna.

## Pendiente

| ID | Estado | Qué lo destraba |
|---|---|---|
| 48 microtareas (ver PLAN.md) | TODO | Ejecución por la sesión de Pasanaku, que ya recibió el plan el 2026-10-24 |
| H7.S2.M4 | TODO, con riesgo de quedar BLOQUEADO | Red hacia `*.161.97.85.216.sslip.io` desde el entorno de la sesión. Si no se habilita, se cierra contra el doble según la regla 65 |

## Evidencia

- Los hallazgos de partida, con `ruta:línea`, están en la sección «Hallazgos de partida» de [PLAN.md](./PLAN.md).
- La evidencia de cada pendiente heredado y de cada ítem ya resuelto está en [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md).

## No cubierto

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


## Verificación 2026-12-08 (fila por fila, en la Mac con Docker y en vivo en TEST)

Pablo avisó que la recarga ya estaba lista. Es cierto para el camino de la persona: CORR-A (`2026-12-04-corr-a-recarga-cuenta`) la implementó, con otro diseño, más chico que este. Se verificó así:

- **En vivo en TEST** con la cuenta sintética A: pedir 25,00 BOB → 201 con QR → pago de prueba 200 → saldo 0,00 → 25,00. El mismo pago con la misma clave, y un segundo pago con otra clave, devuelven la misma transacción y no acreditan dos veces (`evidencia/cierre-1208-recarga-en-vivo-test.txt`). Para poder probarlo hubo que sembrar la billetera de las cuentas sintéticas (nadie emitía `usuario_registrado` para ellas): `2026-12-08-cierre-planes-obsoletos` H1.S1.M4.
- **116 tests de la recarga, 0 fallos** contra PostgreSQL real (`evidencia/cierre-1208-tests-recarga.txt`).

Resultado por fila:
- **7 HECHO:** existen y se probaron (cuadre de partidas, guardia anti-producción, QR guardado, discrepancias, pago simulado idempotente y modo simulado en TEST, más H0).
- **18 DESCARTADO:** 14 son piezas del diseño hexagonal que no se adoptó (clases de dominio, puertos, adaptadores en Flutter y Angular), decididas por Pablo, cuya conducta igual quedó probada; las otras 4 son las «superadas» de antes.
- **2 A MEDIAS:**
  - H7.S2.M4: falta el recorrido desde la app, con capturas.
  - H8.S1.M2: falta el mayor contable.
- **28 TODO, faltas reales:**
  - **H3.S1.M3, asiento espejo en el mayor.** En TEST `asiento_contable` tiene **0 filas** para cualquier operación y nadie consume `recarga_acreditada`. Es lo más importante (regla 91.1.5).
  - Consulta periódica al banco y vencimiento de órdenes por trabajo programado. Hoy el vencimiento solo se controla al confirmar.
  - `GET` de una recarga y la bandeja y ficha de recargas del backoffice.
  - Permisos `RECARGA_VER` y `PASARELA_SIMULAR`.
  - Pantalla del QR con cuenta regresiva en la app, y sus goldens.
  - Los nueve escenarios, la colección Postman y la regresión final.
