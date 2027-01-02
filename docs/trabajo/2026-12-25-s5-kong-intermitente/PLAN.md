# Plan — intermitente de kong H6.S1.M10 en invitacion.e2e (5.ª vuelta)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: docs/trabajo/2026-12-11-dec11-lote20/
- Resultado observable: las filas H1.S1.M8 (dec3-cierres) y H1.S1.M6 (dec3-correcciones-c) reflejan el triage con evidencia de las corridas posteriores al 2026-12-11.
- Kill-test: existe una corrida de ci.yml posterior al 2026-12-11 con f5 en rojo por invitacion.e2e que no está analizada.

## Alcance
- IN: `apps/web/pruebas/e2e/invitacion.e2e.ts` y `apps/web/playwright.config.ts` (solo si la causa queda demostrada); las dos filas del plan; este plan y su reporte.
- OUT: `servicios/`, otros e2e y otros workflows. Ningún timeout ni reintento sin causa demostrada (80.5.2/80.5.3).
- Ambigüedades registradas: ninguna.

## H1 — triage del intermitente
**CA:** Dado el historial de CI posterior al 2026-12-11, cuando se revisa el paso f5, entonces cada rojo de invitacion.e2e queda clasificado (80.4) o se demuestra que no hubo ninguno.
**DoD:** salidas en `evidencia/`, las dos filas actualizadas.
**Estado:** A MEDIAS

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Revisar las corridas de ci.yml posteriores al 2026-12-11 (incluida la de #960) | cada corrida con f5 ejecutado tiene su resultado registrado | `gh api .../runs/<id>/jobs` → `evidencia/corridas-ci-post-1211.txt` | HECHO |
| H1.S1.M2 | Intento de reproducción local con contención distinta a la de las vueltas anteriores | resultado registrado | `playwright test invitacion.e2e.ts -g "sin código" --workers=4 --repeat-each=200 --retries=0 --trace on` + suite completa → `evidencia/repro-local.txt` | HECHO |
| H1.S1.M3 | Causa demostrada y corrección (PRODUCT_BUG/TEST_BUG) | trace de un rojo que explica el fallo | trace de `web-e2e-reporte` de un rojo | A MEDIAS (2026-12-27): no se intentó reproducir en el cierre de recorridos; hace falta un rojo de `web-e2e-reporte` con su trace · **2026-12-30:** hay tres ocurrencias más con trace (runs 48196672466, 48480161733 y 51708965914: 9, 10 y 25 de diciembre), todas `fullPage` de la página de invitación tras `setViewportSize` (`../2026-12-25-s5-kong-intermitente/evidencia/H1.S1.M3-ocurrencias-20261230.txt`). Local 300/300 sin rojo. Detección puesta: `apps/backoffice/e2e/apoyo/captura-diagnosticada.ts` deja `CAPTURA-FALLIDA` en el log sin reintentar. Falta: abrir los traces (artifacts 16236043049, 16370379924 y 17820696075, `gh run download`, desde una máquina que los pueda bajar; vencen a los 90 días) o el próximo rojo con esa línea. · **2026-12-31:** apoyo común espera dos cuadros; CI 52913103627 (44c33b25fb) con `test:e2e` de web 61/61 y `invitacion.e2e` `--repeat-each=60` 300/300 en la Mac. Sigue A MEDIAS: la causa no está demostrada (`../2026-12-31-captura-intermitente/REPORTE.md`). · **2027-01-01:** medida sobre la página real: sin esperar 1 falla en 14251, esperando 0 en 14244; no es concluyente. Sigue A MEDIAS (`../2027-01-01-tareas-sueltas/REPORTE.md`). · **2027-01-02:** experimento con el renderizador frenado 20 veces: 0 fallas en 250 capturas sin esperar y 0 en 250 esperando dos cuadros (corrida 53288598982). Sin causa demostrada; la CI ahora guarda además la salida de errores de Chromium ([reporte](../2027-01-02-matriz-pila/REPORTE.md)). Sigue A MEDIAS. |
| H1.S1.M4 | Filas H1.S1.M8 y H1.S1.M6 actualizadas | las dos filas con las cuatro respuestas | `grep -n "2026-12-25" <dos PLAN.md>` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| El rojo no se repite | causa sin demostrar | trace y reporte ya se suben en el CI (retain-on-failure + upload-artifact `web-e2e-reporte`) |
