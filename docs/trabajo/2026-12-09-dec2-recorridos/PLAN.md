# Plan — Cerrar filas A MEDIAS contra el stack LOCAL real (recorridos E2E)

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-10-24-recorrido-real-local`, `2026-12-08-*`
- Resultado observable: Postgres sembrado + Kafka + servicios + gateway + auditoria corren localmente y Playwright (backoffice/portal) recorre pantallas reales con trace, captura, consola y red limpias; las filas que dependían de «no corrió contra el stack real» pasan a HECHO o quedan A MEDIAS con causa demostrada.
- Kill-test: `curl` al gateway local `/api/v1/sesiones` sin credenciales no devuelve 4xx del servicio real.

## Alcance
- IN: levantar el stack local (Docker, compose del repo / jars), sembrar sintético, E2E Playwright de las filas listadas en la tarea, evidencia, reportes de cada plan tocado.
- OUT: TEST/producción, merge, despliegues, filas con `DECISION_REQUIRED` de negocio (D7/D9 se aplican solo si DECISIONES.md las fija), Flutter en Linux (no hay SDK en el contenedor → A MEDIAS declarado), teléfono real.
- Ambigüedades: ninguna nueva; las de cada plan se heredan.

## H1 — Stack local arriba
**CA:** Dado este contenedor, cuando se consulta readiness del gateway y servicios, entonces responden UP.
**DoD:** salida literal de health en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Docker daemon + Postgres sembrado (aplicar.sql + semillas + dev) | tablas creadas, dev idempotente | `psql` conteo | HECHO — 489 tablas, `evidencia/H1S1M1-*.txt`, `H1-stack-salud.txt` |
| H1.S1.M2 | Kafka (Redis no hizo falta) | tópico creado y consumido por auditoría | logs | HECHO — kafka 7.7.1 en 9092; auditoria asignó particiones `*.indicador_calculado` (log) |
| H1.S1.M3 | Jars/servicios en UP (8 de negocio + publicidad; SIN gateway Kong, declarado) | readiness UP | `curl` health | HECHO — `evidencia/H1-stack-salud.txt` (8×UP; publicidad 8093 UP) |

## H2 — E2E reales
**CA:** Dado el stack local, cuando corre Playwright sobre las pantallas de las filas abiertas, entonces cada una pasa con trace y captura, sin errores de consola ni 5xx.
**DoD:** `yarn --cwd apps/backoffice test:e2e <spec>` PASS + `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | tableros-por-rol H4.S1.M8 / H4.S2.M3 (financiero) | pantalla = API = tabla = origen | `playwright -c playwright.real.config.ts tableros` | HECHO — `evidencia/tableros/` |
| H2.S1.M2 | tableros-por-rol H5.S2.M2 (comercial) y H6.S3.M4 (sistemas) | pantalla = cuadre | idem | A MEDIAS — comercial: ningún operador sembrado con COMERCIAL (422 AP-CU08-10); sistemas: sin Prometheus local |
| H2.S2.M1 | portal-socios H2.S1.M4 | E2E retiro contra backend local real | `playwright -c playwright.local-env.config.ts` | HECHO — 3/3, `evidencia/portal-socios/` |
| H2.S2.M2 | portal-socios H2.S1.M3 (perfil+productos+importación) | 4/4 | idem | HECHO — 2026-12-09 (dec3): 4/4 en perfil+productos+importación contra el stack local con MinIO real (`bitnamilegacy/minio` del espejo); evidencia `2026-12-07-portal-socios-e2e-test/evidencia/H2S1M3-importacion-local-real.txt`. Antes: 3/4 por ENVIRONMENT (sin almacén S3). |
| H2.S3.M1 | backoffice-correccion-y-atlas H1.S1.M2/M3 + H2.S0 recorrido | sesión real local + recorrido de 60 rutas | script Playwright | HECHO — 2026-12-09 (dec3): sesión real local con TOTP y recorrido de las 56 rutas estáticas del backoffice (el «60» del plan incluía rutas con parámetro) con 4 operadores sintéticos: 45 LIMPIAS (sin ≥ 400 ni errores de consola), 11 SIN ACCESO (ningún operador sembrado tiene el permiso: contabilidad/compras, presupuesto, publicidad×8, tablero/comercial) y 0 con error. Script `apps/backoffice/e2e-real/recorrido-de-rutas.real.ts`; matriz `evidencia/H2S3M1-matriz-de-rutas.md`. Primera pasada: 502 de notificaciones/tarifas/garantía y 404/422 de kyc eran ENVIRONMENT (servicios no levantados / cuenta de servicio de kyc); se levantaron y se repitió. No cubierto: loading/vacío/error por ruta, 3 viewports × 2 temas, las 11 sin acceso; la fila origen H2.S0 sigue abierta por eso. |
| H2.S4.M1 | resto de filas listadas (campania, alta-atlas, acceso-por-correo, backoffice-como-atlas, portar-atlas, impl2-sueltos, carril-a, impl-backoffice-viejos, recorrido-real-local) | cerrar o clasificar | reporte | A MEDIAS — 2026-12-09 (dec3), triage de la lista: CERRADAS: carril-a H7.S4.M1 y H7.S5.M1 (D7, D9; #792 ya en `dev`, tests re-corridos), impl-backoffice-viejos H1.S1.M3 (GOBIERNO_SESIONAR, #788 en `dev`). DEJADAS A MEDIAS CON CAUSA: impl-backoffice-viejos H1.S1.M2 (49 textos de vacío por pantalla = contenido de producto), impl2-sueltos H1.S2.M3 (`flutter build apk --release`: no hay SDK Flutter), recorrido-real-local H2.S2.M2 (faltan rutas con parámetro, móvil/tablet/oscuro, mutaciones por la UI y doble revisión de capturas). NO REVISADAS fila por fila (≈45 filas abiertas entre campania-cu-principales, alta-atlas, acceso-por-correo, backoffice-como-atlas y portar-comportamiento-atlas): siguen como estaban. Qué falta exactamente: revisar esas ≈45 filas contra el stack local (`2026-12-09-dec3-cierres/ensayo/README.md`) una por una. Dónde quedó: solo documentación. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Maven Central vía proxy con 404/429 aleatorios | no compilan los jars | reintentos / espejo local fuera del repo |
| 15 GB RAM, 4 CPU | stack completo no entra | arranque por tandas, Regla 65 |
| Sin Flutter SDK | app móvil sin integration_test | A MEDIAS declarado |
