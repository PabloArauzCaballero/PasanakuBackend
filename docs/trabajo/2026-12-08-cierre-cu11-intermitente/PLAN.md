# Plan — Cierre del intermitente CU11ServidorRealTest.corteAntesDeLlegar

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: [2026-12-07-intermitentes-cu64-cu11](../2026-12-07-intermitentes-cu64-cu11/PLAN.md) (H2.S1.M1 quedó A MEDIAS) y H3.S3.M9 de [2026-12-01-mvp-ciclo-central](../2026-12-01-mvp-ciclo-central/PLAN.md)
- Resultado observable: `CU11ServidorRealTest.corteAntesDeLlegar` pasa N corridas seguidas (N ≥ 30) y la causa del intermitente queda demostrada con evidencia.
- Kill-test: bucle de ≥ 30 corridas del test sobre origin/dev (bucle temporal, no commiteado); un solo rojo = no está cerrado.

## Alcance
- IN: `CU11ServidorRealTest`, `ProveedorPythonLocal` (arnés), `ClienteProveedorSimulado`/`RetirosProveedorSimulado` (cliente del producto), `herramientas/proveedor_simulado/servidor.py` solo si la causa está ahí; filas de plan/reporte.
- OUT: timeouts, reintentos, skip (regla 00 §4); otros servicios; refactors.
- Ambigüedades: ninguna.

## H1 — Intermitente CU-11 cerrado con causa demostrada
**CA:** Dado el arnés y el cliente actuales, cuando `corteAntesDeLlegar` corre ≥ 30 veces seguidas, entonces pasa todas, y existe evidencia que explica la causa (o que no se reproduce y por qué).
**DoD:** bucle ≥ 30 en `evidencia/` · `./gradlew :servicios:nucleo-financiero:test` en verde · gates aplicables.
**Estado:** A MEDIAS — microtareas HECHO; la regresión `integrationTest` completa no pudo cerrarse en verde aquí (28 rojos ENVIRONMENT: sin Docker/BD sin semillas; ninguno en CU11/CU10)

### H1.S1 — Reproducir, diagnosticar, corregir
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | BD descartable PG16 en 5433 + esquema aplicado | `sql/aplicar.sql` rc=0 | `psql -f sql/aplicar.sql` → rc=0 | HECHO |
| H1.S1.M2 | Reproducir en bucle ≥ 30 (temporal) sobre dev | N corridas con conteo de rojos | salida en `evidencia/bucle-antes.txt` | HECHO |
| H1.S1.M3 | Causa demostrada (o no reproducida, declarado) | causa explica todos los síntomas | `evidencia/causa.txt` | HECHO |
| H1.S1.M4 | Corrección si hay causa en arnés o producto | rojo→verde en el bucle (kill-test B vs C) | `evidencia/causa.txt` — la corrección ya estaba en dev (9d5252708); sin cambio de código | HECHO |
| H1.S1.M5 | `:servicios:nucleo-financiero:test` completo | 0 fallos | `evidencia/test-nucleo-financiero.txt` (145/0) | HECHO |
| H1.S1.M6 | Cerrar filas de los planes previos | solo con DoD ejecutado | diff | HECHO |

## Riesgos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| No reproduce en esta máquina | No se puede afirmar cierre por reproducción | Declarar A MEDIAS; kill-test con fallo inyectado |
