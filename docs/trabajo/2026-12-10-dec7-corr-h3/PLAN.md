# Plan — dec7-corr-h3: filas abiertas de H3 del plan de correcciones

- Fecha: 2026-12-10 · Repos afectados: este monorepo · Predecesor: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`, `2026-12-10-dec6-corr-h3a` (6/6 HECHO)
- Rama: `claude/dec7-corr-h3-20261210` desde `origin/dev` + `origin/claude/dec6-corr-h3a-20261210`
- Resultado observable: cada fila abierta de H3 pasa a `HECHO` con salida literal, o queda `A MEDIAS` con las cuatro respuestas y la parte ajena simulada en tres niveles (regla 65).
- Kill-test: las filas H3.S4.M5, S5.M2, S5.M3, S7.M1, S7.M3, S7.M4, S8.M2, S8.M3, S8.M5 siguen sin cerrar y no hay pruebas dirigidas nuevas.

## Alcance
- IN: H3.S4.M5, H3.S5.M2, H3.S5.M3, H3.S7.M1, H3.S7.M3, H3.S7.M4, H3.S8.M2, H3.S8.M3, H3.S8.M5 (plan de correcciones) y el pendiente de dec6-corr-h3a (mesa de entrega en solo lectura).
- OUT: H3.S3.M8 y H3.S8.M7 (externas), iPhone, firma de Pablo, parámetros regulatorios sin fuente (97.5.4), despliegues, push a dev/test/main.
- Ambigüedades (supuesto, **a confirmar con Pablo**): se usan las decisiones D1–D32 y la opción recomendada de cada fila; umbrales regulatorios (UIF/monitoreo de retiros) quedan como parámetro del registro central sin valor inventado (la regla falla cerrada y nombra lo que falta).

## H1 — Cierre de filas abiertas de H3
**CA:** Dado el estado de cada fila, cuando se ejercitan los caminos correcto/límite/inválido, entonces la fila cumple su CA.
**DoD:** pruebas dirigidas con salida literal en `evidencia/`; gates antes del PR.
**Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.M1 | H3.S8.M3 comisión sin descuentos/exenciones, línea aparte | `CU36ResolverPrecio` no admite descuento/exención | `:servicios:tarifas:test --tests '*Comision*'` | TODO |
| H1.M2 | H3.S8.M2 `garantia`/`entregas` leen del registro | parámetro sin cargar bloquea y nombra | prueba dirigida | TODO |
| H1.M3 | H3.S8.M5 «qué grupos afecta» | vista y contrato | prueba dirigida | TODO |
| H1.M4 | H3.S7.M1 `POST /reclamos/propios` | reclamo idempotente + matriz negativa | webTest | TODO |
| H1.M5 | H3.S7.M3 logro de grupo persistido e idempotente | `UNIQUE(clave_idempotencia)` | integrationTest | TODO |
| H1.M6 | H3.S4.M5 disolución aprobada se ejecuta | evento con tipo + consumidor | integrationTest | TODO |
| H1.M7 | H3.S5.M2 retiros automáticos con alerta | normal sale; alerta retiene con motivo | integrationTest | TODO |
| H1.M8 | H3.S5.M3 detección UIF conectada | caso sintético → alerta, caso, reporte | integrationTest | TODO |
| H1.M9 | H3.S7.M4 pantallas Flutter | capturas | flutter test | TODO |
