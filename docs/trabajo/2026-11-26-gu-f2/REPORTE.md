# Reporte — GU-f2: cuenta de servicio vencida o revocada en el login

> **AVANCE: 3 / 3 — 100,0 %.** (cierre de sueltos 2026-12-08; `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-26-gu-f2/PLAN.md`)

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl2-sueltos-20261208`
- Peldaño de evidencia alcanzado: backend `TESTED` (integración contra Postgres real por Testcontainers); bóveda `VERIFIED`; prueba visual `VERIFIED_FUNCTIONAL_ONLY` (backend simulado, declarado).
# Reporte — Lote F2: cuentas de servicio, vencimiento en el login y capturas
- Fecha: 2026-12-08 (reporte creado en el cierre de sueltos; el trabajo es de 2026-11-26) · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia: F2.M1 `TESTED` contra PostgreSQL real; F2.M2 `VERIFIED` (bóveda); F2.M3 `VERIFIED_FUNCTIONAL_ONLY` con visual completa.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Una cuenta de servicio vencida o revocada recibe AP-CU04-02 sin sesión | `./gradlew :servicios:identidad:integrationTest --tests '*CU04CuentaDeServicioTest'` | PASS, 4 casos, 0 fallos · `../2026-12-08-impl2-sueltos/evidencia/gu-f2-m1-test.txt` |
| H1.S1.M2 | CU-04 (flujo 1b) y CU-136 documentados; la bóveda no tiene fallas | `python3 scripts/verificar_boveda.py` | PASS · `../2026-12-08-impl2-sueltos/evidencia/gu-f2-m2-boveda.txt` |
| H1.S1.M3 | Pantallas «Roles internos» y «Cuentas de servicio» en 3 viewports × 2 temas | `npx playwright test e2e/visual-roles-y-cuentas-de-servicio.e2e.ts --workers=1` | PASS, 30 passed · `../2026-12-08-impl2-sueltos/evidencia/gu-f2-m3-e2e-visual.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
Ver `../2026-12-08-impl2-sueltos/evidencia/` (salidas literales recortadas).

## No cubierto
- 24 de las 30 capturas no se miraron una a una (se miró una muestra de 6 que cubre viewports, temas y estados).
- El E2E usa el backend simulado con datos sintéticos: prueba diseño, estados y consola, no al servicio.
- La prueba de integración corrió en esta sesión contra Postgres 16 de Testcontainers; no se corrió en TEST.

## Desvíos del plan
Ninguno.

## Riesgos residuales
- Hallazgo visual ajeno (no corregido): en tablet oscuro de «Roles internos» la columna «Origen» recorta la insignia y «PERSONALIZADOS» parte la palabra.

## Decisiones y ambigüedades
Ninguna nueva.
Ninguna.
## Cierre de sueltos 2026-12-08
Estados del PLAN actualizados con evidencia en `evidencia/` (triage contra `origin/dev` ef4874cc8; PostgreSQL 16 local, Flutter 3.44.8, doble de lo externo declarado en cada fila).
### No cubierto (consolidado)
Capturas con backend simulado (Prism), no contra el servidor real; flujo de segundo factor y rotación no ejercitados; modal «Nuevo rol» cortado en el borde inferior del viewport sin verificar el scroll.
