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
**Estado:** HECHO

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
**CA:** PR en borrador con CI en verde. **DoD:** corridas citadas. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H1.S3.M1 | Gates locales (regenerar, verificar_*, spotless, barrido) | Sin deriva | salida literal | HECHO |
| H1.S3.M2 | PR en borrador a dev y CI en verde | Corridas verdes | `gh pr checks` | HECHO |

## H2 — Correcciones de la revisión independiente del PR #1293 (sobre `b7e2abe15e`)
**CA:** Dado un aviso del banco sin conciliar, una firma ajena o la cuenta rechazada, cuando se intenta reenviar, entonces no
sale ninguna orden. **DoD:** cada control con una prueba que falla sin él; CI del PR en verde. **Estado:** HECHO

### H2.S1 — Hallazgos
**CA:** ídem H2. **DoD:** ídem. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | ALTA: una devolución (parcial o total) o una incidencia abierta que nombre una orden frena pedir y aprobar, comprobado bajo candado | Antes del pedido, entre pedido y aprobación y a la vez: no sale otra orden | `CU28ReenvioAvisosDelBancoTest`, roja sin el control | HECHO |
| H2.S1.M2 | MEDIA: firmas del reenvío atadas a la sesión e inmutables tras la aprobación | Con `svc_entregas` no se firma por otro ni se cambia lo aprobado | `CU28ReenvioFirmasTest`, roja sin los disparadores; `aplicar.sql` dos veces | HECHO |
| H2.S1.M3 | BAJA 1: quien aprueba ve banco y cuenta enmascarada; no se reenvía a la cuenta rechazada; la aprobación lleva la cuenta mirada | A la rechazada: AP-CU28-32; cuenta cambiada: AP-CU28-34 | `CU28ReenvioCuentaTest`, `reenvio.spec.ts` | HECHO |
| H2.S1.M4 | BAJA 2: referencia de la constancia FINANCIERO en el catálogo y fuera del DETAIL de PostgreSQL | El error de la base no la repite | `CU28ReenvioCuentaTest`, roja con `logServerErrorDetail: true` | HECHO |
| H2.S1.M5 | BAJA 3: prueba que defiende `referencia_proveedor IS NULL` en la escritura | Sin la condición, roja | `CU28ReenvioDeEntregaTest` | HECHO |
| H2.S1.M6 | PLAN y REPORTE con el caso de la devolución | Archivos al día | este archivo y `REPORTE.md` | HECHO |
| H2.S1.M7 | CI del PR en verde con las correcciones | Corridas verdes | `gh pr checks 1293` | HECHO: `d7d2573ad0`, corridas 53170876791 y 53170876126 |

## H3 — Ajustes antes de encender el interruptor (segunda revisión; rama `claude/f1-reenvio-ajustes-20270101`)
**CA:** Dado una devolución con su incidencia cerrada, o una constancia cambiada después de pedir, cuando se intenta
aprobar, entonces no sale ninguna orden; y toda vista de la cuenta deja rastro. **DoD:** pruebas rojas sin cada cambio y CI
en verde. **Estado:** A MEDIAS

### H3.S1 — Correcciones
**CA:** ídem H3. **DoD:** ídem. **Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (verificación) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | La devolución frena aunque su incidencia esté cerrada | Parcial y total en RESUELTA: no se pide ni se aprueba | `CU28ReenvioAvisosDelBancoTest` | HECHO |
| H3.S1.M2 | Cambiar la constancia exige un pedido nuevo | Aprobar con el pedido anterior: AP-CU28-34, aun reponiéndolo por SQL | `CU28ReenvioFirmasTest`; `aplicar.sql` dos veces | HECHO |
| H3.S1.M3 | Rastro de lectura al mostrar la cuenta | Fila en `registro_acceso_datos`, también apagado | `CU28ReenvioCuentaTest` | HECHO |
| H3.S1.M4 | PR en borrador y CI en verde | Corridas verdes | `gh pr checks` | EN CURSO: falta la corrida |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Confirmación tardía en paralelo con la aprobación | Doble pago | Candado de las órdenes rechazadas antes de escribir |
| Poco disco | Corridas fallidas | Solo pruebas dirigidas |

## Dobles (regla 65)
El proveedor de desembolso es el simulado; no hay consulta de estado al banco: la constancia la carga una persona.
