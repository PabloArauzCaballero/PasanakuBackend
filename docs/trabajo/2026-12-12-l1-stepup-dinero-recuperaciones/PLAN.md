# Plan — L1: step-up en dos pasos en actos de dinero y en recuperaciones de acceso

- Fecha: 2026-12-12 · Repos: PasanakuBackend (solo `apps/backoffice`) · Predecesor: `docs/trabajo/2026-12-12-stepup-dos-pasos/`
- Rama: `claude/l1-stepup-dinero-recuperaciones-20261212` · Base del PR: `wip/claude/stepup-dos-pasos-20261212` (no está en `dev`)
- Resultado observable: una operadora con factor por correo (D39) pide el código en la verificación de cuenta destino y
  al aprobar una recuperación de acceso, el campo dice de dónde sale el código, y la verificación usa ese factor. Aprobar
  una recuperación manda `{motivo, evidenciaMfa}` atada a `APROBAR_RECUPERACION` + id.
- Kill-test: con `tipoDeFactor: CORREO` en el desafío, ¿la verificación sale con `{tipo: CORREO}`? ¿El POST de aprobación
  lleva `evidenciaMfa`? Si no, no está hecho.

## Hallazgos (fase 1)
- `FirmaAtada` (`rutas/sistemas/dominio/firma-atada.ts`) usa `pasoDeSeguridadAtado()` → `obtenerEvidenciaAtada`: abre y
  verifica en una sola corrida con `tipo: 'TOTP'` fijo.
- Único consumidor de `FirmaAtada` en el backoffice: `cumplimiento/cuentas-destino/pantalla-de-cuenta-destino.ts`
  (vía `sistemas/compartido/campo-de-firma.ts`). **No hay pantallas de entregas ni de retiros** que la usen
  (grep de `AUTORIZAR_ENTREGA|APROBAR_RETIRO|EMITIR_DESEMBOLSO|RECHAZAR_RETIRO`: solo `paso-de-seguridad-v2.ts` y
  `operaciones.json`).
- Recuperaciones: `decision-de-recuperacion.ts` manda `{motivo}`; `RecuperacionesDeAcceso.java` `aprobar` llama
  `reglas.exigirStepUp(ctx, evidenciaMfa, APROBAR_RECUPERACION, id)` → `AP-CU08-09` si falta. `identidad.yaml`
  `EntradaDecisionDeRecuperacion.evidenciaMfa`: obligatoria al aprobar, opcional al rechazar (rechazar la ignora).
- `errores-de-cuenta.ts` no mapea `AP-CU08-09`.

## Alcance
- IN: `firma-atada.ts`, `campo-de-firma.ts` (vista de `FirmaAtada`, único consumidor = cuenta destino), pantalla y textos
  de cuenta destino y sus specs/e2e, `acceso/recuperaciones/*`, `acceso/dominio/cuenta.ts`, `errores-de-cuenta.ts`, specs/e2e nuevos.
- OUT: `desafio-en-curso.ts`, `dialogo-de-acto.ts`, `paso-de-seguridad-v2.ts` (borrar `obtenerEvidenciaAtada` queda como
  seguimiento: el archivo lo comparten otros carriles), `errores-de-gobierno.ts` (sus textos de AP-CU04-04 hablan de
  «aplicación» aunque el factor sea correo: se anota).
- Ambigüedades:
  - «Pantallas de entregas y retiros»: no existen en el backoffice. Supuesto: el alcance real es cuenta destino. Confirmar con Pablo.
  - Cuenta destino: la atadura depende del id que escribe la persona. Supuesto: botón «Pedir el código» (valida el id
    antes); con TOTP se puede escribir sin pedirlo (se abre solo). Confirmar UX con Pablo.
  - Rechazar recuperación: sin step-up (contrato: opcional; servicio: no la exige).

## H1 — Firma atada en dos pasos
**CA:** Dado un desafío con `tipoDeFactor: CORREO`, cuando la operadora pide el código, lo escribe y confirma, entonces la
verificación va contra ese desafío con `{tipo: CORREO}` y la operación lleva la evidencia. **DoD:** gates del encargo.
**Estado:** HECHO

### H1.S1 — Firma atada, campo y pantalla de cuenta destino
**CA:** el flujo de dos pasos se ve y se ejercita en la pantalla. **DoD:** specs y e2e de abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `FirmaAtada` sobre `DesafioEnCurso` (pedir, reenviar, código recién enviado, reabrir tras rechazo del código) | spec nuevo `firma-atada.spec.ts` en verde (correcto/límite/inválido) | `ng test` del spec | HECHO (evidencia/h1m1-firma-atada-spec.txt) |
| H1.S1.M2 | `CampoDeFirma` dice de dónde sale el código y ofrece pedir/reenviar | spec de la pantalla muestra la etiqueta de correo | `ng test` cuentas-destino | HECHO (evidencia/h1m3-cuenta-destino-specs.txt) |
| H1.S1.M3 | Cuenta destino usa el pedido (valida el id antes) y textos sin «aplicación» fijo | specs de cuenta destino en verde, incl. caso CORREO | `ng test` cuentas-destino | HECHO (evidencia/h1m3-cuenta-destino-specs.txt) |
| H1.S1.M4 | `obtenerEvidenciaAtada`/`pasoDeSeguridadAtado` sin uso fuera de specs | grep vacío | `grep -rn` | HECHO (evidencia/h1m4-sin-uso.txt: solo las definiciones) |
| H1.S1.M5 | E2E cuenta destino con correo, backend simulado (`page.route`) | Playwright verde | `yarn pw` del archivo | HECHO (evidencia/h1m5-e2e-cuenta-destino.txt) |

## H2 — Recuperaciones con step-up
**CA:** Dado una solicitud PENDIENTE, cuando la operadora aprueba con motivo y código, entonces el POST `/aprobacion` lleva
`{motivo, evidenciaMfa}` atada a `APROBAR_RECUPERACION` + id; `AP-CU08-09` vuelve al campo del código. **Estado:** HECHO

### H2.S1 — Diálogo de decisión y errores
**CA:** igual al del hito. **DoD:** specs y e2e de abajo. **Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `errores-de-cuenta.ts` mapea AP-CU08-09 al campo `codigo` | spec en verde | `ng test` | HECHO (evidencia/h2-acceso-specs.txt) |
| H2.S1.M2 | `decision-de-recuperacion.ts`: aprobar abre el desafío, pide código, manda evidencia; rechazar igual que antes | spec nuevo en verde (3 niveles) | `ng test` | HECHO (evidencia/h2-acceso-specs.txt) |
| H2.S1.M3 | E2E aprobación con correo, backend simulado | Playwright verde | `yarn pw` del archivo | HECHO (evidencia/h2m3-e2e-recuperacion.txt) |

## H3 — Gates y entrega
**CA:** gates del encargo en verde y PR listo para revisión. **DoD:** salidas en `evidencia/`. **Estado:** HECHO

### H3.S1 — Gates y PR
**CA:** idem. **DoD:** idem. **Estado:** HECHO

| ID | Microtarea | DoD | Estado |
|---|---|---|---|
| H3.S1.M1 | typecheck + eslint + verificar_frontend | salidas pegadas | HECHO (evidencia/h3m1-gates.txt) |
| H3.S1.M2 | PR borrador → listo, REPORTE.md | PR #942 listo para revisión | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Otro carril toca `campo-de-firma.ts` | conflicto | se declara en el PR; único consumidor es cuenta destino |
| Doble de identidad ≠ real | falso verde | se declara: falta prueba en TEST con D39 |
