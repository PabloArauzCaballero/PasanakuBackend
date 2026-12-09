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
| H1.S1.M1 | Docker daemon + Postgres sembrado (aplicar.sql + semillas + dev) | 442 tablas | `psql` conteo | TODO |
| H1.S1.M2 | Kafka + Redis | tópico produce/consume | consola | TODO |
| H1.S1.M3 | Jars/servicios + gateway en UP | readiness UP | `curl` health | TODO |

## H2 — E2E reales
**CA:** Dado el stack local, cuando corre Playwright sobre las pantallas de las filas abiertas, entonces cada una pasa con trace y captura, sin errores de consola ni 5xx.
**DoD:** `yarn --cwd apps/backoffice test:e2e <spec>` PASS + `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | tableros-por-rol H4.S2.M3 / H5.S2.M2 / H6.S3.M4 (tablero financiero/comercial/sistemas) | pantalla carga contra stack real | `test:e2e tablero-*` | TODO |
| H2.S2.M1 | portal-socios H2.S1.M3 y H2.S1.M4 | E2E corre contra backend real | `test:e2e` del portal | TODO |
| H2.S3.M1 | backoffice-correccion-y-atlas H1.S1.M2/M3 + H2.S0 recorrido | sesión real local + recorrido | script Playwright | TODO |
| H2.S4.M1 | resto de filas listadas (campania, alta-atlas, acceso-por-correo, backoffice-como-atlas, portar-atlas, impl2-sueltos) | clasificar con evidencia | reporte | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Maven Central vía proxy con 404/429 aleatorios | no compilan los jars | reintentos / espejo local fuera del repo |
| 15 GB RAM, 4 CPU | stack completo no entra | arranque por tandas, Regla 65 |
| Sin Flutter SDK | app móvil sin integration_test | A MEDIAS declarado |
