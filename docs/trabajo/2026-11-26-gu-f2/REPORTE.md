> **AVANCE: 3 / 3 — 100,0 %.** (cierre de sueltos 2026-12-08; `python3 .claude/hooks/plan_status.py --path docs/trabajo/2026-11-26-gu-f2/PLAN.md`)

# Reporte — Lote F2: cuentas de servicio, vencimiento en el login y capturas

- Fecha: 2026-12-08 (reporte creado en el cierre de sueltos; el trabajo es de 2026-11-26) · Plan: [PLAN.md](./PLAN.md)
- Peldaño de evidencia: F2.M1 `TESTED` contra PostgreSQL real; F2.M2 `VERIFIED` (bóveda); F2.M3 `VERIFIED_FUNCTIONAL_ONLY` con visual completa.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Cuenta de servicio vencida/revocada no abre sesión | `integrationTest --tests *CU04CuentaDeServicioTest` | PASS 4/4 (`evidencia/m1-cu04-cuenta-servicio.txt`) |
| H1.S1.M2 | CU-04 y CU-136 documentados | `python3 scripts/verificar_boveda.py` | PASS exit 0 (`evidencia/m2-verificar-boveda.txt`) |
| H1.S1.M3 | 30 capturas 3 anchos × 2 temas miradas | `playwright test e2e/visual-roles-y-cuentas-de-servicio.e2e.ts` | PASS 30 (`evidencia/m3-e2e-visual-2026-12-08.txt`) |

## A medias
Ninguna.

## Pendiente
Ninguna.

## Cierre de sueltos 2026-12-08
Estados del PLAN actualizados con evidencia en `evidencia/` (triage contra `origin/dev` ef4874cc8; PostgreSQL 16 local, Flutter 3.44.8, doble de lo externo declarado en cada fila).

### No cubierto (consolidado)
Capturas con backend simulado (Prism), no contra el servidor real; flujo de segundo factor y rotación no ejercitados; modal «Nuevo rol» cortado en el borde inferior del viewport sin verificar el scroll.
