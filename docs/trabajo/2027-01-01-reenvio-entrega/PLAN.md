# Plan — Volver a enviar una entrega cuya orden rechazó el banco

- Fecha: 2027-01-01 · Repo: PasanakuBackend · Predecesor: docs/trabajo/2026-12-31-reenviar-entrega (opción B)
- Decisión del dueño (2027-01-01, por clic): opción B — constancia del banco, una persona pide y otra aprueba.
- Resultado observable: desde la bandeja de desembolsos, Tesorería carga la constancia y pide; otra persona aprueba con
  segundo factor y sale una sola orden nueva.
- Kill-test: dos aprobaciones a la vez dejan más de una orden viva, o quien pidió logra aprobar.

## Alcance
- IN: servicio `entregas` (contrato, caso de uso, columnas por el modelo, interruptor), su composición de entorno, la
  bandeja de desembolsos del backoffice, CU-28, declaraciones de las pruebas de contrato.
- OUT: `emitirOrdenDesembolso` (sigue en 410), servicio `identidad`, `apps/movil`, la pantalla de Cobranza, permisos y
  cargos, el asiento de un pago informado sobre una orden rechazada, servidores.
- Decisiones técnicas: permisos existentes (pedir `ENTREGA_EJECUTAR`, aprobar `ENTREGA_AUTORIZAR`, como la retoma de la
  condición 181); segundo factor con el acto existente `EMITIR_DESEMBOLSO` (aprobar emite una orden) y sin convivencia;
  columnas en `orden_desembolso` (sin tabla nueva).
- Ambigüedades: asiento del pago sobre una orden rechazada (Contabilidad).

## H1 — Reenvío entre dos personas con constancia
**CA:** Dado una orden rechazada, cuando una persona pide con la constancia y otra aprueba con segundo factor, entonces
sale una sola orden nueva; cualquier otra combinación se rechaza sin efecto.
**DoD:** pruebas dirigidas en verde, gates locales y CI del PR en verde, REPORTE.md.
**Estado:** EN CURSO

### H1.S1 — Servidor
**CA:** ídem H1. **DoD:** pruebas de `entregas`. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Columnas y restricciones por el modelo | La base rechaza aprobar a quien pidió; aplica dos veces | `python3 scripts/generar_ddl.py` + `psql -f aplicar.sql` dos veces | HECHO |
| H1.S1.M2 | Contrato (versión menor): consultar, pedir, aprobar | `:contractTest` en verde | `./gradlew contractTest` dirigido | HECHO |
| H1.S1.M3 | Casos de uso, interruptor apagado, errores | Una orden por aprobación; frenos | `integrationTest --tests '*Reenvio*'` | HECHO |
| H1.S1.M4 | Pruebas: autorización negativa, dos a la vez, duplicado, tardía antes/después, asientos | Todas en verde | ídem + web test | HECHO |

### H1.S2 — Backoffice
**CA:** pedir y aprobar desde la bandeja, con cargando/vacío/error/sin permiso/apagado y sin doble envío.
**DoD:** vitest dirigido, lint y tipos. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Acción y diálogo «Volver a enviar» | Los estados se ven en la prueba de componente | `vitest` del archivo + `tsc` + `eslint` | HECHO |

### H1.S3 — Cierre
**CA:** PR en borrador con CI en verde. **DoD:** corridas citadas. **Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Gates locales (regenerar, verificar_*, spotless, barrido) | Sin deriva | salida literal | HECHO |
| H1.S3.M2 | PR en borrador a dev y CI en verde | Corridas verdes | `gh pr checks` | EN CURSO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Confirmación tardía en paralelo con la aprobación | Doble pago | Candado de las órdenes rechazadas antes de escribir |
| Poco disco | Corridas fallidas | Solo pruebas dirigidas |

## Dobles (regla 65)
El proveedor de desembolso es el simulado; no hay consulta de estado al banco: la constancia la carga una persona.
