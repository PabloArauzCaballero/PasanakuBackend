# Plan — dec7-corr-h3: filas abiertas de H3 del plan de correcciones

- Fecha: 2026-12-10 · Repos afectados: este monorepo · Predecesor: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`, `2026-12-10-dec6-corr-h3a` (6/6 HECHO)
- Rama: `claude/dec7-corr-h3-20261210` desde `origin/dev` + `origin/claude/dec6-corr-h3a-20261210`
- Resultado observable: cada fila abierta de H3 pasa a `HECHO` con salida literal, o queda `A MEDIAS` con las cuatro respuestas y la parte ajena simulada en tres niveles (regla 65).
- Kill-test: las filas H3.S4.M5, S5.M2, S5.M3, S7.M1, S7.M3, S7.M4, S8.M2, S8.M3, S8.M5 siguen sin cerrar y no hay pruebas dirigidas nuevas.

## Alcance
- IN: H3.S4.M5, H3.S5.M2, H3.S5.M3, H3.S7.M1, H3.S7.M3, H3.S7.M4, H3.S8.M2, H3.S8.M3, H3.S8.M5 (plan de correcciones) y el pendiente de dec6-corr-h3a (mesa de entrega en solo lectura).
- OUT: H3.S3.M8 y H3.S8.M7 (externas), iPhone, firma de Pablo, parámetros regulatorios sin fuente (97.5.4), despliegues, push a dev/test/main.
- Reapertura 2026-12-25 (rama `claude/s4-comision-registro-20261225` desde `dev`): las filas M1, M2 y M3 se retoman. Descubrimiento: el código de las tres ya llegó a `dev` desde `dec9-lote1` (M1) y `dec10-lote3` (M2, M3); esta sesión re-ejecuta sus pruebas dirigidas en esta rama y cierra con evidencia propia en `evidencia/s4-*`. M3 se registra `DECISION_REQUIRED`.
- Ambigüedades (supuesto, **a confirmar con Pablo**): se usan las decisiones D1–D32 y la opción recomendada de cada fila; umbrales regulatorios (UIF/monitoreo de retiros) quedan como parámetro del registro central sin valor inventado (la regla falla cerrada y nombra lo que falta).

## H1 — Cierre de filas abiertas de H3
**CA:** Dado el estado de cada fila, cuando se ejercitan los caminos correcto/límite/inválido, entonces la fila cumple su CA.
**DoD:** pruebas dirigidas con salida literal en `evidencia/`; gates antes del PR.
**Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Las nueve filas
**CA:** según cada fila · **DoD:** la salida pegada de cada fila
**Estado:** HECHO (2026-12-30, plata-hecha)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H3.S8.M3 comisión sin descuentos/exenciones, línea aparte | `CU36ResolverPrecio` no admite descuento/exención; la comisión viaja como línea aparte del mismo QR y se asienta aparte | `:servicios:tarifas:test --tests '*Comision*'` + `:servicios:aportes:integrationTest --tests '*CU21ComisionEnLaOrden*'` | HECHO (2026-12-30, plata-hecha): línea aparte en el QR (`CU21ComisionEnLaOrden*` 8/8) y la devolución ya deja contra-asiento: `nucleo-financiero` consume `tarifas.comision_devuelta` (`CUConsumoDeComisionDevuelta*` y Kafka, 14/14). `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CUConsumoDeComisionDevueltaTest.java:16`, `servicios/aportes/src/test/java/bo/aportaya/aportes/CU21ComisionEnLaOrdenTest.java:18`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M2 | H3.S8.M2 `garantia`/`entregas` leen del registro | un parámetro sin cargar bloquea y nombra el código | `:servicios:garantia:test --tests '*RegistroDeParametrosPorHttp*' --tests '*ParametrosDelModeloA*'` + `:servicios:entregas:test --tests '*EnfriamientoDeCuentasPorRegistro*'` | HECHO contra doble · 2026-12-25 (s4): código de `dec10-lote3` ya en `dev`, re-ejecutado: `RegistroDeParametrosPorHttpTest` 4/4, `ParametrosDelModeloATest` 4/4 («un parametro sin cargar falla nombrando el codigo, sin valor por defecto»), `EnfriamientoDeCuentasPorRegistroTest` 4/4 (422, 500, vacía, ilegible, cero, lentitud, sin credencial = falla cerrado), regresión `CURecargoPorMora`+`CUSolvenciaPeriodica` 6/6, `CU18*` 48/48 y `CU28Rechazos`+`CU28TitularDelDestino` 14/14 contra PostgreSQL real; productor `CU132*` 29/29 y `ParametrosWebTest` 19/19. El registro real de `tarifas` no se levantó junto a los consumidores (doble HTTP en tres niveles). `evidencia/s4-m2-garantia-entregas.txt` |
| H1.S1.M3 | H3.S8.M5 «qué grupos afecta» | vista y contrato | prueba dirigida | HECHO (2026-12-30, plata-hecha): decidido por el dueño (grupos que no arrancaron, misma moneda). `grupos-que-afecta.spec.ts` en verde dentro de `test:front`. `apps/backoffice/src/app/rutas/configuracion/parametros/modelo-pantalla-parametros.ts:48`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M4 | H3.S7.M1 `POST /reclamos/propios` | reclamo idempotente + matriz negativa | webTest | HECHO · `ReclamoPropioResilienciaTest` 3/3 + `ReclamoPropioWebTest` 3/3 |
| H1.S1.M5 | H3.S7.M3 logro de grupo persistido e idempotente | `UNIQUE(clave_idempotencia)` | integrationTest | HECHO (2026-12-30, plata-hecha): `GrupoPerfecto*` 28/28, incluido el consumidor al cerrarse el ciclo. `servicios/transparencia/src/test/java/bo/aportaya/transparencia/GrupoPerfectoAlCerrarseElCicloResilienciaTest.java:75`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H1.S1.M6 | H3.S4.M5 disolución aprobada se ejecuta | evento con tipo + consumidor | integrationTest | HECHO contra doble · `DisolucionPorAcuerdoDelGrupoResilienciaTest` 3/3 |
| H1.S1.M7 | H3.S5.M2 retiros automáticos con alerta | normal sale; alerta retiene con motivo | integrationTest | HECHO contra doble · `RetencionPorAlertaResilienciaTest` 3/3, `RetiroConMonitoreoWebTest` 3/3 |
| H1.S1.M8 | H3.S5.M3 detección UIF conectada | caso sintético → alerta, caso, reporte | integrationTest | HECHO contra doble · `DeteccionDeFraccionamientoResilienciaTest` 3/3 |
| H1.S1.M9 | H3.S7.M4 pantallas Flutter | capturas | flutter test | HECHO contra doble · goldens 28/28, capturas miradas |
