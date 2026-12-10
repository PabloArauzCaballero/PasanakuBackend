# Plan — Filas A MEDIAS de alta-atlas, campaña CU, portar-atlas y recorrido-real-local

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec2-recorridos`, `2026-12-09-dec2-organizador`
- Resultado observable: cada fila A MEDIAS de los 4 planes de origen queda HECHO (DoD corrido, salida en `evidencia/`), DESCARTADO por decisión D1–D32, o A MEDIAS/BLOQUEADO con causa demostrada y simulación de tres niveles (regla 65).
- Kill-test: `flutter --version` y `curl` a `:8081/actuator/health/readiness` — sin SDK ni stack no se cierra ninguna fila de runtime.

## Alcance
- IN: filas A MEDIAS de `2026-10-11-alta-atlas-sesion-premium` (excepto H6.S2.M3, de Pablo), `2026-10-03-campania-cu-principales`, `2026-09-30-portar-comportamiento-atlas`, `2026-10-24-recorrido-real-local`.
- OUT: teléfono real / iPhone de Pablo, TEST/producción, merge, filas de decisión de negocio sin D.
- Ambigüedades: ninguna nueva; B18 (`SOLICITUD_INGRESO_VER`) sigue sin decisión de Pablo.

## H1 — Entorno
**CA:** Dado este contenedor, cuando se consulta el SDK y el stack, entonces se sabe qué filas son ejecutables.
**DoD:** salidas en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Flutter SDK Linux de la versión fijada en el repo | `flutter --version` = versión fijada | `flutter --version` | HECHO — Flutter 3.44.8 / Dart 3.12.2 |
| H1.S1.M2 | Stack local (Postgres, Kafka, servicios) | readiness UP | `curl /actuator/health/readiness` | HECHO — 8 servicios + tarifas UP (`evidencia/h1-levantar.txt`) |

## H2 — alta-atlas (Flutter)
**CA:** Dado el SDK Linux, cuando se corren goldens y suites, entonces el resultado queda pegado.
**DoD:** salida literal de `flutter test`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | H10.S1.M6 goldens de la app en Linux | 0 diffs | `flutter test test/goldens` | HECHO — 364/364 |
| H2.S1.M2 | H10.S1.M7 goldens de `diseno_flutter` en Linux | 0 diffs | `flutter test` en el paquete | HECHO — 466 + 58 generadores |
| H2.S2.M1 | Filas H3.S3.M3, H8.S4.M4, H10.S3.M1 (cerradas) | HECHO con evidencia | tests | HECHO |
| H2.S2.M2 | Filas H2.S1.M1, H6.S3.M8, H10.S2.M1-M5 (teléfono/AVD/cuenta de ensayo) | clasificar con evidencia | reporte | A MEDIAS — no hay AVD ni teléfono en el contenedor; ver REPORTE · **2026-12-10 (dec8 lote4):** exige AVD/teléfono/cuenta de ensayo (hardware): sin cambios. Sigue A MEDIAS · dec9-lote8 2026-12-10: sin cambio; AVD/teléfono/cuenta de ensayo son hardware. |

## H3 — campaña CU (stack)
**CA:** Dado el stack local, cuando se reejecutan las filas, entonces cada una cierra o queda clasificada.
**DoD:** salida en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | H3.S1.M1/M2 CU-90 organizador (D25 lo elimina) | DESCARTADO por D25 | decisión | HECHO |
| H3.S2.M1 | H3.S6.M1 y H3.S14.M1 en runtime | salida pegada | scripts `ensayo/` | HECHO |
| H3.S3.M1 | H7.S1.M3, H7.S2.M1, H5.S4.M5, H5.S5.M1, H5.S6.M1, H6.S8.M1 | cerrar o clasificar | idem | HECHO — 2026-12-10 (dec11-lote10): stack local con `identidad`, `kyc`, MinIO, Postgres y Kafka. Las seis filas que nombra están HECHO en `docs/trabajo/2026-10-03-campania-cu-principales/PLAN.md` (H7.S1.M3, H7.S2.M1, H5.S4.M5, H5.S5.M1, H5.S6.M1, H6.S8.M1) y las dos que exigían `kyc`+almacén se re-ejecutaron hoy: H7.S1.M3 aprobación 200 → `ACTIVO/BASICO` → login 200 → sesión usable → credencial mala 422 (`docs/trabajo/2026-12-10-dec11-lote10/evidencia/h7s1m3-salida.txt`); H7.S2.M1 expediente `EN_REVISION` en la cola (`docs/trabajo/2026-12-10-dec11-lote10/evidencia/h7s2m1-salida.txt`); campaña completa (ejecutor `campania`, sin modificar) con 0 respuestas 5xx (`docs/trabajo/2026-12-10-dec11-lote10/evidencia/H3S3M1-campania-completa.txt`, clasificación `docs/trabajo/2026-12-10-dec11-lote10/evidencia/H3S3M1-clasificacion.md`). No cubierto: Kong real y capturas del backoffice (vigentes las de dec3). |

## H4 — portar-atlas H1.S1.M4 y recorrido-real-local H2.S2.M2
| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | portar-atlas H1.S1.M4 y recorrido-real-local H2.S2.M2 | clasificar con evidencia | reporte | HECHO · 2026-12-10 (orquestador, en vivo contra TEST): espejo de recorrido-real-local H2.S2.M2 (y portar-atlas H1.S1.M4, ya cerrada); evidencia en ese plan. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Flutter SDK o sin red al SDK | no hay goldens | regla 65: doble + A MEDIAS declarado |
| Maven vía proxy inestable | no compilan jars | reintentos |
