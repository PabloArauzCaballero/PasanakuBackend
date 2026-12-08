# Plan — Correcciones, hitos impares (sesión impl4)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-11-21-plan-correcciones/PLAN.md`
- Resultado observable: las filas A MEDIAS de los hitos impares que solo esperaban Docker/Postgres quedan cerradas con su DoD corrido, y las filas del marketplace F5 quedan DESCARTADO por D15.
- Kill-test: una fila pasa a HECHO sin salida pegada en `evidencia/`.

## Alcance
- IN: filas TODO y A MEDIAS de H1, H3, H5 del plan maestro. Se trabaja en este orden: D15 → filas A MEDIAS que esperaban Docker → TODO de H1 → TODO de H3 (lo que alcance el turno).
- OUT: hitos pares; despliegues; merge; push a dev/test/main.
- Ambigüedades: ninguna nueva. Filas de Cumplimiento (H3.S3.M8, H3.S8.M6) siguen BLOQUEADO DECISION_REQUIRED (siguen sin decidir según DECISIONES.md).

## H1 — Cierre de lo que esperaba Docker
**CA:** Dado el entorno con Docker, cuando se corren las pruebas de integración pendientes, entonces cada fila A MEDIAS cierra o declara con precisión lo que falta.
**DoD:** salida literal en `evidencia/`; avance con `plan_status.py`.
**Estado:** TODO

### H1.S1 — Descartes por decisión y filas con Docker
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Marcar DESCARTADO H5.S1.M2, M4, M5 citando D15 en el plan maestro | Las tres filas dicen DESCARTADO con D15 | `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-21-plan-correcciones/PLAN.md` | HECHO (evidencia/h1s1m1-plan-status.txt) |
| H1.S1.M2 | Correr `CU04CuentaNoHabilitadaTest` y `CU04TotpTest` (identidad) con Docker | Pruebas verdes | `./gradlew :servicios:identidad:integrationTest --tests '*CU04*'` | HECHO (evidencia/h1s1m2-suites.txt, h1s1m3-residuo-junit.txt) |
| H1.S1.M3 | Correr `ResiduoDeRedondeoTest` (garantia) | Prueba verde | `./gradlew :servicios:garantia:test --tests '*ResiduoDeRedondeoTest'` | HECHO (evidencia/h1s1m2-suites.txt, h1s1m3-residuo-junit.txt) |
