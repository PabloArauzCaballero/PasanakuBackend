# Plan — Cierre de los planes tanda2 (L1, L2, L3L5, L4L6)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (solo `docs/trabajo/`) · Predecesor: [tanda2-l1](../2026-11-21-tanda2-l1/PLAN.md), [l2](../2026-11-21-tanda2-l2/PLAN.md), [l3l5](../2026-11-21-tanda2-l3l5/PLAN.md), [l4l6](../2026-11-21-tanda2-l4l6/PLAN.md)
- Resultado observable: cada microtarea abierta de los cuatro planes queda HECHO con su DoD re-ejecutado y la salida en `evidencia/`, DESCARTADO por superada, BLOQUEADO solo por una DECISION_REQUIRED con su pregunta, o igual que antes con el triage anotado.
- Kill-test: una microtarea marcada HECHO cuyo comando de su fila no pasa hoy sobre `origin/dev`.

## Alcance
- IN: filas y evidencia de los cuatro PLAN/REPORTE; código solo si una microtarea lo exige.
- OUT: todo lo que no sea esa carpeta; no se tocó código de producto en esta sesión.
- Ambigüedades registradas: ver REPORTE.

## H1 — Cierre de planes
**CA:** Dado cada plan, cuando se lee su tabla, entonces cada estado coincide con lo que `origin/dev` hace hoy.
**DoD:** `python3 .claude/hooks/plan_status.py --root .` coherente con los REPORTE de cada plan.
**Estado:** A MEDIAS

### H1.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Entorno de verificación: PostgreSQL 16 en 5433 con `sql/aplicar.sql` y `dockerd` para Testcontainers | `./gradlew :servicios:aportes:integrationTest --tests '*CU21P16AperturaRepetidaTest'` corre | ese comando → BUILD SUCCESSFUL, 6 tests 0 fallas (`../2026-11-21-tanda2-l1/evidencia/H2.S1.M5-cuotas-al-abrir-periodo.txt`) | HECHO |
| H1.S1.M2 | Cerrar lo cerrable de L1 | 14/20 | `plan_status.py` · 2026-12-09 (`plan_status.py`): 15/20; abiertas H1.S1.M5, H1.S1.M13 (A MEDIAS) y H2.S1.M3 (TODO); el triage de cada una está en el plan de L1. M5 exige validar consumidores en TEST; M13 es esquema con datos vivos (respaldo + expandir/contraer); H2.S1.M3 es DECISION_REQUIRED de contabilidad (qué códigos reemplazan a 9.x) · 2026-12-09 (dec3-cierres-2, revisado contra `dev` dd2a0e81c): L1 15/20 (sin cambio); abiertas M5 (retirar ENTREGA_EJECUTAR: exige validar consumidores en TEST), M13 (particionar webhook_pasarela: esquema con datos vivos, respaldo + expandir/contraer) y H2.S1.M3 (DECISION_REQUIRED de contabilidad: códigos que reemplazan 9.x; D21 fijó solo los de comisión 1.2.01/4.1/2.2.01, no el reemplazo de 9.x). Ninguna cerrable sin TEST o sin decisión; no se tocó código. | A MEDIAS |
| H1.S1.M3 | Cerrar lo cerrable de L2 | 16/22 | `plan_status.py` · 2026-12-09: 22/27 (el plan creció a 27 filas); abiertas H1.S1.M2, H1.S2.M4, H1.S2.M7 (A MEDIAS) y H1.S2.M6, H1.S2.M8 (TODO); triage en el plan de L2 · 2026-12-09 (dec3-cierres-2, revisado contra `dev` dd2a0e81c): L2 23/27 (subió de 22); abiertas H1.S1.M2 (DROP de tablas de subasta en TEST: D27 lo autoriza con backup restaurado y conteo previo, procedimiento en el REPORTE de dec2-subastas; requiere TEST), H1.S2.M4 (`politica_cobertura`: D27 no la nombra → decisión de Pablo), H1.S2.M7 (contrato nuevo entre servicios para cifras de disolución/reemplazo) y H1.S2.M8 (depende de plataforma). | A MEDIAS |
| H1.S1.M4 | Cerrar lo cerrable de L3L5 | 14/29 | `plan_status.py` · 2026-12-09: 17/30; abiertas 13 (H1.S1.M5/M7/M8, H1.S2.M1/M6/M7/M9/M10/M11, H2.S1.M1/M2, H3.S1.M3/M4); triage en el plan de L3L5 · 2026-12-09 (dec3-cierres-2, revisado contra `dev` dd2a0e81c): L3L5 18/30 (subió de 17); abiertas 12. Por D25 el organizador profesional salió de grupos/backoffice/móvil (dec2-organizador 7/9) pero H2.S1.M1/M2 siguen A MEDIAS hasta contraer `servicios/organizador` (dec2-organizador H4.S1.M2: backup restaurado + decisión sobre publicidad y CU-93). H3.S1.M4 (pantalla CU-132 por parámetro, versiones y aprobación) es código frontend nuevo con prueba visual 3×2 y no existe aún (la `pantalla-de-tarifario` es CU-34, otra cosa). El resto son lotes de dinero/contrato por servicio (regla 91.6/98.8) o decisiones de negocio (H1.S2.M10 vínculo usuario↔anunciante). | A MEDIAS |
| H1.S1.M5 | Cerrar lo cerrable de L4L6 | 18/30 | `plan_status.py` · 2026-12-09: 21/30; abiertas 9 (H1.S3.M2/M8/M9, H1.S4.M4, H2.S1.M1-M4, H2.S1.M13); triage en el plan de L4L6 · 2026-12-09 (dec3-cierres-2, revisado contra `dev` dd2a0e81c): L4L6 22/30 (subió de 21 al cerrar H2.S1.M4, app sin subasta, con Flutter 3.44.8: analyze 0 issues, test 2118 passed, simulado 554 passed; `dec3-cierres-2/evidencia/H1S1M2-*`). Abiertas 8: H1.S3.M2/M8/M9, H1.S4.M4, H2.S1.M1/M2/M3 y H2.S1.M13 (retiros y organizador, encadenadas a L1/L3 y a la contracción del organizador). | A MEDIAS |
