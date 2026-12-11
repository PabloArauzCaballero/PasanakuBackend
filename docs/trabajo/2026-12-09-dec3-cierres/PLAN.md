# Plan — Cierres dec3: filas abiertas de 10 planes chicos

- Fecha: 2026-12-09 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-09-dec2-*`, `2026-12-08-*`
- Resultado observable: cada fila abierta de los 10 planes queda HECHO con su DoD corrido y salida en la evidencia de su plan, o queda A MEDIAS/BLOQUEADO con la causa demostrada y (regla 65) simulada en tres niveles si falta un colaborador.
- Kill-test: una fila marcada HECHO cuyo comando no pasa hoy sobre `origin/dev`.

## Alcance
- IN: filas y evidencia de los planes listados; código solo si una fila lo exige.
- OUT: `2026-09-28-testflight-ios` y toda fila que exige a Pablo en persona (firma D32, iPhone, ticket de GitHub, asesor jurídico, proveedores); contracción de tablas en TEST; despliegues.
- Ambigüedades: ninguna nueva.

## H1 — Revisión fila por fila
**CA:** Dado cada fila abierta de los 10 planes, cuando se re-ejecuta su DoD sobre `origin/dev`, entonces su estado coincide con lo observado.
**DoD:** `python3 .claude/hooks/plan_status.py --path <PLAN>` por plan, citado en REPORTE.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | impl-backoffice-viejos H1.S1.M3 (GOBIERNO_SESIONAR, #788 ya en dev) | webTest 6/6 | `:servicios:cumplimiento:webTest --tests '*SesionDeComiteWebTest*'` | HECHO — rc=0, 6/6 (`2026-12-08-impl-backoffice-viejos/evidencia/H1S1M3-sesionar-comite.txt`) |
| H1.S1.M2 | impl3-decisiones-producto H3.S1.M4 (decidir y declarar paso 2, D12) | grep con la lectura viva | `grep -rn cesion_derecho servicios/*/src/main` | HECHO — `CesionRepositorio.java:22`; contracción real pasó a H3.S1.M5 del plan origen |
| H1.S1.M3 | impl3 H1.S1.M2 (`AgregadosRepositorioTest` con base real, D10) | casos verdes | `:servicios:transparencia:integrationTest --tests '*AgregadosRepositorioTest*'` | HECHO — rc=0, 6/6 (`2026-12-08-impl3-decisiones-producto/evidencia/H1-integracion-repositorio.txt`) |
| H1.S1.M4 | impl-backoffice-viejos H1.S1.M2 (49 vacíos por pantalla) | 0 en la auditoría | auditoría + specs · 2026-12-09 (dec3-cierres-2): HECHO por el cierre de impl-backoffice-viejos H1.S1.M2 (ver su fila; spec `vacios-con-explicacion` 1 passed, `docs/trabajo/2026-12-09-dec3-cierres-2/evidencia/H1S1M1-spec-vacios.txt`). | HECHO |
| H1.S1.M5 | cierre-tanda2 M2–M5 (recontar) | números = `plan_status.py` | `plan_status.py` | HECHO — recuento 2026-12-09 escrito en las 4 filas (las filas origen siguen A MEDIAS: exigen TEST, respaldo o decisión) |
| H1.S1.M6 | organizador H2.S1.M2 y H4.S1.M2 | triage honesto | lectura del código | HECHO · 2026-12-10: espejo de dec2-organizador H2.S1.M2 y H4.S1.M2, las dos cerradas. `docs/trabajo/2026-12-10-dec6-corr-h12/evidencia/H5S1M3-contraccion-en-test.txt` |
| H1.S1.M7 | produccion-beta H2.S1.M3 y H3.S1.M1 | triage | stack integrado | HECHO · 2026-12-11 (dec11 lote13): fila espejo; sus dos fuentes están cerradas: H2.S1.M3 de `2026-12-09-dec2-produccion-beta/PLAN.md` (HECHO: rechazo vivo con tope 0 y pago en marcha, CU-69 sin frenar por el supuesto D31 a confirmar con Pablo) y H3.S1.M1 (D32 firmada por Pablo en #825, `dec3-cierres-2/evidencia/H1S1M4-D32-inventario.txt`). |
| H1.S1.M8 | kong H6.S1.M10 (intermitente de invitacion.e2e) | causa demostrada | trace del CI | A MEDIAS · dec9-lote4 2026-12-10: Qué anda: primer trace real analizado (falla la primera captura tras `setViewportSize`). Qué no anda: la causa no esta demostrada y no hay trace nuevo; no se arregla a ciegas (regla 80.5.3). Qué falta exactamente: reproducir el intermitente con trazas. TEST: en el host (Mac) con el stack arriba, desde `apps/web`: `yarn playwright test invitacion.e2e --repeat-each=30 --workers=1 --trace on --retries=0`; si falla alguna, adjuntar el trace de la primera captura fallida para demostrar la causa. Dónde quedó: sin codigo tocado · (historial) A MEDIAS — primer trace real analizado (falla la primera captura tras `setViewportSize`); hipótesis sin demostrar, sin arreglo especulativo. H1.S3.M5 (ticket de GitHub y reclonado) es de Pablo: NO tocada · re-triage dec3-cierres-2: sin cambio. La causa sigue sin demostrar; no hay trace nuevo en `dev` que analizar y no se aplica arreglo especulativo. H1.S3.M5 (ticket de GitHub/reclonado, D20) es de Pablo: no tocada. · **2026-12-10 (dec7):** triage vigente: la hipótesis del intermitente de `invitacion.e2e` sigue sin demostrar; no se arregla a ciegas (regla 80.5.3). · **2026-12-10 (dec8-lote8):** triage vigente: sin trace nuevo; la hipótesis sigue sin demostrar y no se arregla a ciegas (regla 80.5.3). H1.S3.M5 es de Pablo. |
| H1.S1.M9 | MinIO local: portal-socios H2.S1.M3, recorridos H2.S2.M2, correcciones-resto H1.S1.M4 | importación PASS contra S3 local | playwright / compose | HECHO — 7/7 E2E del portal contra stack local con MinIO real (portal-socios H2.S1.M3 y recorridos H2.S2.M2 HECHO); correcciones-resto H1.S1.M4 queda A MEDIAS (pide `docker compose ps`, no construido) |
| H1.S1.M10 | recorridos H2.S3.M1 (sesión real y recorrido de rutas del backoffice) | recorrido con matriz | `playwright -c playwright.real.config.ts recorrido-de-rutas` | HECHO — 56 rutas: 45 limpias, 11 sin acceso, 0 con error (`2026-12-09-dec2-recorridos/evidencia/H2S3M1-matriz-de-rutas.md`) |
| H1.S1.M11 | carril-a H7.S4.M1 y H7.S5.M1 (parte de recorridos H2.S4.M1; D7, D9) | tests de #792 en `dev` | integración/web de grupos, identidad, nucleo-financiero | HECHO — 4/4, 10/10, 3/3, 8/8, 11/11 (`2026-10-16-backoffice-carril-a/evidencia/cierre-2026-12-09/`) |
| H1.S1.M12 | gates, merge origin/dev, REPORTE, PR a dev | gates verdes | ver tarea | HECHO — merge sin conflictos; `verificar_criterios` sin divergencias; generadores sin diff; `spotlessApply testBarrido generateOpenApiClients` rc=0; PR en el REPORTE |
