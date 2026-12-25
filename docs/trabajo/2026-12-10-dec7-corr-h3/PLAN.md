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
**Estado:** A MEDIAS (M1 A MEDIAS, M3 BLOQUEADO por DECISION_REQUIRED)

### H1.S1 — Las nueve filas
**CA:** según cada fila · **DoD:** la salida pegada de cada fila
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | H3.S8.M3 comisión sin descuentos/exenciones, línea aparte | `CU36ResolverPrecio` no admite descuento/exención; la comisión viaja como línea aparte del mismo QR y se asienta aparte | `:servicios:tarifas:test --tests '*Comision*'` + `:servicios:aportes:integrationTest --tests '*CU21ComisionEnLaOrden*'` | A MEDIAS · 2026-12-25 (s4): **qué anda**, re-ejecutado en esta rama contra PostgreSQL 16 real: línea aparte en el QR (cuota 500.00 → QR 512.50, comisión 12.50, al pozo 500.00), idempotencia y cotización caída falla cerrado (`CU21ComisionEnLaOrden*` 13/13, `ComisionDePasanakuPorHttp*` 9/9); devengo y asiento aparte D 1.2.01 14.12 = H 4.1 12.50 + H 2.2.01 1.62, mismo evento dos veces = un asiento (`CU31*` 25/25); devolución idempotente con tope (`CU33*` 32/32). **Qué no anda:** la devolución de la comisión no genera contra-asiento en el mayor (`nucleo-financiero` no consume `tarifas.comision_devuelta`), y 91.6.4 exige el caso de reversa con contra-asiento. **Qué falta:** consumidor en `nucleo-financiero` (fuera del alcance de esta sesión). **Dónde:** `claude/s4-comision-registro-20261225`, sin cambios de código, `evidencia/s4-m1-*`, `s4-tarifas.txt` |
| H1.S1.M2 | H3.S8.M2 `garantia`/`entregas` leen del registro | un parámetro sin cargar bloquea y nombra el código | `:servicios:garantia:test --tests '*RegistroDeParametrosPorHttp*' --tests '*ParametrosDelModeloA*'` + `:servicios:entregas:test --tests '*EnfriamientoDeCuentasPorRegistro*'` | HECHO contra doble · 2026-12-25 (s4): código de `dec10-lote3` ya en `dev`, re-ejecutado: `RegistroDeParametrosPorHttpTest` 4/4, `ParametrosDelModeloATest` 4/4 («un parametro sin cargar falla nombrando el codigo, sin valor por defecto»), `EnfriamientoDeCuentasPorRegistroTest` 4/4 (422, 500, vacía, ilegible, cero, lentitud, sin credencial = falla cerrado), regresión `CURecargoPorMora`+`CUSolvenciaPeriodica` 6/6, `CU18*` 48/48 y `CU28Rechazos`+`CU28TitularDelDestino` 14/14 contra PostgreSQL real; productor `CU132*` 29/29 y `ParametrosWebTest` 19/19. El registro real de `tarifas` no se levantó junto a los consumidores (doble HTTP en tres niveles). `evidencia/s4-m2-garantia-entregas.txt` |
| H1.S1.M3 | H3.S8.M5 «qué grupos afecta» | vista y contrato | prueba dirigida | BLOQUEADO · DECISION_REQUIRED (decisión de negocio, Pablo). Pregunta concreta en el REPORTE (§Decisiones): qué grupos «afecta» un cambio de parámetro, si se filtra por parámetro/moneda, y si basta el contrato `GET /grupos/backoffice`. Hoy hay una vista del backoffice (`dec10-lote3`) hecha con un supuesto que contradice al de este trabajo; no se toca código hasta la decisión |
| H1.S1.M4 | H3.S7.M1 `POST /reclamos/propios` | reclamo idempotente + matriz negativa | webTest | HECHO · `ReclamoPropioResilienciaTest` 3/3 + `ReclamoPropioWebTest` 3/3 |
| H1.S1.M5 | H3.S7.M3 logro de grupo persistido e idempotente | `UNIQUE(clave_idempotencia)` | integrationTest | A MEDIAS · `GrupoPerfectoResilienciaTest` 4/4 antes del merge del tren 3; el merge retiró el consumidor propio y el REPORTE la bajó a A MEDIAS (el plan no se había actualizado: corregido 2026-12-25). Qué anda: el logro y su `UNIQUE`. Qué falta: verificar el consumidor `OtorgarGrupoPerfectoAlCerrarseElCiclo` que hoy está en `dev` (transparencia, fuera del alcance de s4; no re-ejecutado) |
| H1.S1.M6 | H3.S4.M5 disolución aprobada se ejecuta | evento con tipo + consumidor | integrationTest | HECHO contra doble · `DisolucionPorAcuerdoDelGrupoResilienciaTest` 3/3 |
| H1.S1.M7 | H3.S5.M2 retiros automáticos con alerta | normal sale; alerta retiene con motivo | integrationTest | HECHO contra doble · `RetencionPorAlertaResilienciaTest` 3/3, `RetiroConMonitoreoWebTest` 3/3 |
| H1.S1.M8 | H3.S5.M3 detección UIF conectada | caso sintético → alerta, caso, reporte | integrationTest | HECHO contra doble · `DeteccionDeFraccionamientoResilienciaTest` 3/3 |
| H1.S1.M9 | H3.S7.M4 pantallas Flutter | capturas | flutter test | HECHO contra doble · goldens 28/28, capturas miradas |
