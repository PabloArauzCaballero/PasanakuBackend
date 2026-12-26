# Plan — Corrida 8 de TEST: alarmas, marketplace moderado y soporte

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `docs/trabajo/2026-12-25-e6-union-de-alarmas`
- Resultado observable: una sola rama con #1162, la cadena de alarmas (#1164), #1109 (condición 126) y el soporte (#983), probada como conjunto.
- Kill-test: las suites de los servicios tocados y todos los controles del CI, sobre la unión.

## Alcance
- IN: unir esas cuatro puntas y corregir lo que solo se rompe al juntarlas.
- OUT: #1107 y #1079 (condición 203, van en `-h29`), las puntas de las corridas 5 y 6 (las pasa F1).
- Ambigüedades registradas: ninguna.

## H1 — La unión
**CA:** Dadas las cuatro puntas revisadas, cuando se juntan, entonces cada una conserva su comportamiento.
**DoD:** controles del CI, suites y esquema en verde.
**Estado:** HECHO

### H1.S1 — Unir y probar
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Unir las cuatro puntas | Sin choques a medio resolver | `git diff --check` y `verificar_boveda.py` → 0 | HECHO |
| H1.S1.M2 | ALR-11 vigila el reparto al terminar un grupo | El contrato lo exige | `:plataforma:comun-pruebas:contractTest` → 0 | HECHO |
| H1.S1.M3 | Reversar un reembolso: sí el de una cuota, no el que salió del fondo de garantía | Las pruebas de los dos lados pasan | `:servicios:nucleo-financiero:integrationTest` → 0 fallas | HECHO |
| H1.S1.M4 | Ejemplos del simulador al día con el contrato de soporte | Cada ejemplo cumple su esquema | `yarn workspace @aportaya/simulado test:front` → 711 | HECHO |
| H1.S1.M5 | Suites, controles del CI, front y esquema | 0 fallas | ver REPORTE | HECHO |
