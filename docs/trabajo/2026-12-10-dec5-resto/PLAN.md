# Plan — dec5-resto: filas abiertas de los planes de endurecimiento y correcciones

- Fecha: 2026-12-10 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec4-endurecimiento`, `2026-12-09-dec3-correcciones-a`
- Resultado observable: menos huecos en `python3 scripts/verificar_matriz_negativa.py` (hoy 104), cada uno con una prueba negativa de objeto ajeno que corre contra Postgres real.
- Kill-test: `python3 scripts/verificar_matriz_negativa.py` sigue en 104.

## Alcance
- IN: pruebas negativas (BOLA) de los servicios con menos huecos; triage honesto del resto de filas.
- OUT: H15.S1.*, H16.S1.M3/M4 (externas); todo lo que exige iPhone/clave SSH/decisión de Pablo; reescritura del arnés H14 al modelo ADR-056 (diseño propio, no cabe en este turno).
- Ambigüedades: ninguna nueva.

## H1 — Huecos de la matriz negativa
**CA:** Dado un endpoint con `{id}`, cuando otro actor lo pide, entonces hay una prueba que afirma 401/403/404.
**DoD:** `python3 scripts/verificar_matriz_negativa.py` baja huecos; tests del servicio en verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Huecos de entregas, kyc, notificaciones | huecos 0 en esos 3 | `verificar_matriz_negativa.py` + test del servicio | HECHO · 104→100 huecos; 3 pruebas verdes (`evidencia/H1S1M1-matriz.txt`) |
| H1.S1.M2 | Huecos de inversiones y catalogos/rutas publicas (excepciones declaradas con motivo) | huecos de esos baja, sin falsos positivos | idem | HECHO · 100→89 (inversiones 0); `evidencia/H1S1M2-matriz.txt`. garantia/nucleo-financiero/aportes siguen: su BOLA vive en casos de uso con base real, no se cierra con un mock |
| H1.S1.M3 | Triage del resto de filas con evidencia | cada fila con estado honesto | REPORTE | HECHO · ver REPORTE.md (sección A medias y Pendiente) |

### Microtarea agregada en el camino (regla 20.6.6)
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M4 | `POST /cobranza/restricciones/{id}/levantamiento` exigía `GRUPO_ADMINISTRAR` (cualquier organizador); CU-27 dice que lo levanta cobranza/cumplimiento | organizador/participante → 403 sin llegar al caso de uso; cobranza → 200 | `webTest` garantia + matriz negativa | HECHO · permiso → `COBRANZA_GESTIONAR`; 70 tests verdes (`evidencia/H1S1M3-levantar-restriccion.txt`). 100→87 huecos en total |
| H1.S1.M5 | nucleo-financiero: huecos de `consultarCuentaBancariaDeSocio` y `liberarRetencionDelMercado` | huecos 0 en el servicio | integrationTest + webTest | HECHO · 87→85 (`evidencia/H1S1M5-nucleo-financiero.txt`) |
| H1.S1.M6 | aportes: vínculos declarados a `obligacionAjena` y `webhookFirmaInvalida` (existían, el detector no las leía) + `cobroDeCuotaRetirado` excepción (410 incondicional) | huecos 0 en aportes | webTest aportes | HECHO · 85→82 (`evidencia/H1S1M6-aportes.txt`) |
