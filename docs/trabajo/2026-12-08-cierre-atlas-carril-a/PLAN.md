# Plan — Cierre de los cinco planes de Atlas / carril A

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (solo `docs/trabajo`) · Predecesor: los cinco planes de octubre
- Resultado observable: cada microtarea no cerrada de los cinco planes tiene estado honesto con evidencia (HECHO / DESCARTADO por superación / bloqueo real con la pregunta concreta).
- Kill-test: `python3 .claude/hooks/plan_status.py --root .` muestra una microtarea abierta sin motivo vigente.

## Alcance
- IN: PLAN.md y REPORTE.md de los cinco planes, `evidencia/cierre-2026-12-08/`.
- OUT: código de producto, Flutter/emulador, servicios (H9.S1.M4 queda `TODO`).
- Ambigüedades: runner canónico de goldens, D-15, finalidades A-8, voz TTS, lista de tipos de usuario → Pablo.

## H1 — Triage y cierre
**CA:** Dado cada microtarea abierta, cuando se contrasta con `origin/dev`, entonces queda HECHO con salida, DESCARTADO con trabajo sustituto, o abierta con causa vigente.
**DoD:** `plan_status.py` refleja los estados; evidencia pegada.
**Estado:** HECHO

| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Triage portar-comportamiento-atlas (5) | estado honesto | `evidencia/cierre-2026-12-08/` del plan | HECHO |
| H1.S1.M2 | Triage pendientes-carril-a (2) | estado honesto | `gh api pulls/97,109,110` + runs de `dev` | HECHO |
| H1.S1.M3 | Triage backoffice-carril-a (3) y acceso-por-correo (1) | estado honesto | grep de semilla/ruta; generar_semillas ×2 | HECHO |
| H1.S1.M4 | Triage alta-atlas (13) | estado honesto | `which flutter adb emulator` vacío | HECHO |
