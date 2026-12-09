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
| H2.S1.M2 | tableros-por-rol H5.S2.M2 (comercial) y H6.S3.M4 (sistemas) | pantalla = cuadre | idem | A MEDIAS — 2026-12-09 (dec3). **Comercial: HECHO en stack local** (D-ninguna; el recorrido en TEST lo hace el orquestador desde la Mac): el 422 AP-CU08-10 era que el operador no tenía perfil interno; `ensayo/perfil_interno.py` (andamiaje de base descartable) + `asignar_rol.py` por API real (201) le dan COMERCIAL a USR000008; `tableros.real.ts` «con el permiso» PASS (API = `indicador_kpi` = origen `identidad.usuario`, USUARIOS_NUEVOS=2), capturas 3 viewports × 2 temas inspeccionadas, red/consola sin inesperados: `evidencia/tableros/corrida-comercial-positiva.txt`. Los 4 emisores se reiniciaron para que auditoría recibiera sus indicadores (ya documentado). **Sistemas (H6.S3.M4): sigue A MEDIAS** — no hay Prometheus local; qué falta: levantar Prometheus + Collector y un operador con `TABLERO_SISTEMAS_VER`; no se simuló en tres niveles en esta sesión. No cubierto: tablero de sistemas. · 2026-12-09 (dec4) Sistemas (H6.S3.M4): `GET /indicadores/operacion/endpoints` de `auditoria` REAL contra un DOBLE de Prometheus (contrato `/api/v1/query`; no es Prometheus ni el Collector) en tres niveles: correcto (3 endpoints con 4xx/5xx/p95), límite (lista vacía con fuenteDisponible=true ≠ fuente caída; NaN descartado y serie en 0 filtrada; empate ordenado por servicio/método/ruta; limite=1) e inválido (500, cuerpo no JSON, status=error y respuesta más lenta que el timeout de 3 s → fuenteDisponible=false, nunca lista vacía); autorización negativa: participante 403 AP-SEG-01, sin token 401 (`2026-12-09-dec4-cierres/evidencia/H1S1M2-sistemas-doble-prometheus.txt`). Sigue A MEDIAS: falta contra Prometheus + Collector reales y las capturas de la pantalla de sistemas en 3 viewports × 2 temas (la pantalla = la fuente no se comparó). Quedó contra doble. |
| H2.S2.M1 | portal-socios H2.S1.M4 | E2E retiro contra backend local real | `playwright -c playwright.local-env.config.ts` | HECHO — 3/3, `evidencia/portal-socios/` |
| H2.S2.M2 | portal-socios H2.S1.M3 (perfil+productos+importación) | 4/4 | idem | HECHO — 2026-12-09 (dec3): 4/4 en perfil+productos+importación contra el stack local con MinIO real (`bitnamilegacy/minio` del espejo); evidencia `2026-12-07-portal-socios-e2e-test/evidencia/H2S1M3-importacion-local-real.txt`. Antes: 3/4 por ENVIRONMENT (sin almacén S3). |
| H2.S3.M1 | backoffice-correccion-y-atlas H1.S1.M2/M3 + H2.S0 recorrido | sesión real local + recorrido de 60 rutas | script Playwright | HECHO — 2026-12-09 (dec3): sesión real local con TOTP y recorrido de las 56 rutas estáticas del backoffice (el «60» del plan incluía rutas con parámetro) con 4 operadores sintéticos: 45 LIMPIAS (sin ≥ 400 ni errores de consola), 11 SIN ACCESO (ningún operador sembrado tiene el permiso: contabilidad/compras, presupuesto, publicidad×8, tablero/comercial) y 0 con error. Script `apps/backoffice/e2e-real/recorrido-de-rutas.real.ts`; matriz `evidencia/H2S3M1-matriz-de-rutas.md`. Primera pasada: 502 de notificaciones/tarifas/garantía y 404/422 de kyc eran ENVIRONMENT (servicios no levantados / cuenta de servicio de kyc); se levantaron y se repitió. No cubierto: loading/vacío/error por ruta, 3 viewports × 2 temas, las 11 sin acceso; la fila origen H2.S0 sigue abierta por eso. |
| H2.S4.M1 | resto de filas listadas (campania, alta-atlas, acceso-por-correo, backoffice-como-atlas, portar-atlas, impl2-sueltos, carril-a, impl-backoffice-viejos, recorrido-real-local) | cerrar o clasificar | reporte | A MEDIAS — 2026-12-09 (dec3), triage de la lista: CERRADAS: carril-a H7.S4.M1 y H7.S5.M1 (D7, D9; #792 ya en `dev`, tests re-corridos), impl-backoffice-viejos H1.S1.M3 (GOBIERNO_SESIONAR, #788 en `dev`). DEJADAS A MEDIAS CON CAUSA: impl-backoffice-viejos H1.S1.M2 (49 textos de vacío por pantalla = contenido de producto), impl2-sueltos H1.S2.M3 (`flutter build apk --release`: no hay SDK Flutter), recorrido-real-local H2.S2.M2 (faltan rutas con parámetro, móvil/tablet/oscuro, mutaciones por la UI y doble revisión de capturas). NO REVISADAS fila por fila (60 filas abiertas entre campania-cu-principales, alta-atlas, acceso-por-correo, backoffice-como-atlas y portar-comportamiento-atlas): siguen como estaban. Qué falta exactamente: revisar esas 60 filas contra el stack local (`2026-12-09-dec3-cierres/ensayo/README.md`) una por una. Dónde quedó: solo documentación. · 2026-12-09 (dec3-resto): no se revisaron las 60 filas una por una; muestreo de las abiertas con causa verificada: portar-comportamiento-atlas H1.S1.M4 y alta-atlas H3.S3.M3/H6.S2.M3/H6.S3.M8/H10.S1.M6-7/H10.S2.* exigen Flutter SDK, teléfono real o AVD (no hay en el contenedor); acceso-por-correo-y-backoffice H5.S1.M1 sigue DECISION_REQUIRED (tabla Atlas→Pasanaku de 69 códigos no existe; DoD de idempotencia de semillas se mantiene); backoffice-como-atlas H7.S1.M3 exige credencial de Pablo en TEST; campania H3.S1.M1/M2/H3.S6.M1/H7.S1.M3 BLOQUEADOS por B1/B8/B11/B32 (defectos de producto registrados, no re-ejecutados). Siguen A MEDIAS/BLOQUEADO con esas causas. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Maven Central vía proxy con 404/429 aleatorios | no compilan los jars | reintentos / espejo local fuera del repo |
| 15 GB RAM, 4 CPU | stack completo no entra | arranque por tandas, Regla 65 |
| Sin Flutter SDK | app móvil sin integration_test | A MEDIAS declarado |
