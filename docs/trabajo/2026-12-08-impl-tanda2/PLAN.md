# Plan — Implementación de lo abierto de tanda2 (sesión autónoma)

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend · Predecesor: [cierre-tanda2](../2026-12-08-cierre-tanda2/PLAN.md)
- Resultado observable: lo abierto de L1/L3L5/ejec15 que se puede hacer sin decisión de negocio queda implementado con su DoD y evidencia.
- Kill-test: el CHECK `ck_pago_canal` acepta `FONDO_GARANTIA` en una base nueva.

## Alcance
- IN: `docs/entidades/03_aportes_pagos_qr.puml`, `02_grupos_turnos.puml`, `sql/` generado, filas de los planes tanda2 y ejec15.
- OUT: servicios Java, apps, OpenAPI, plataforma.
- Ambigüedades registradas: ver REPORTE.

## H1 — Cierre de lo abierto
**CA:** Dado cada microtarea abierta de los seis planes, cuando se lee su fila, entonces está HECHO con salida, A MEDIAS con las cuatro respuestas o BLOQUEADO por una pregunta concreta.
**DoD:** `python3 .claude/hooks/plan_status.py --root .` coherente con REPORTE.
**Estado:** A MEDIAS

### H1.S1 — Microtareas

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | ejec15: filas HECHO leídas como TODO por el parser (texto «TODO OK» en la celda de estado) | plan_status ejec15 33/33 | `python3 .claude/hooks/plan_status.py --root .` → 33/33 | HECHO |
| H1.S1.M2 | L1 H2.S1.M4: canal de cobro solo QR y billetera | INSERT con FONDO_GARANTIA falla | psql, `../2026-11-21-tanda2-l1/evidencia/H2.S1.M4-canales-solo-qr-y-billetera.txt` | HECHO |
| H1.S1.M3 | L1 H2.S1.M3: retirar cuentas 9.x | base nueva sin 9.x | psql | BLOQUEADO (DECISION_REQUIRED, pregunta en la fila de L1) |
| H1.S1.M4 | L3L5 H1.S1.M6: CHECK >= 0 en importes de grupos | INSERT negativo falla | psql, `../2026-11-21-tanda2-l3l5/evidencia/H1.S1.M6-importes-no-negativos-grupos.txt` | A MEDIAS (falta moneda y liquidacion_calculada) |
| H1.S1.M5 | Resto de TODO de L3L5/L4L6/L2 sin CA ni DoD declarados | cada uno con CA propio | — | A MEDIAS (no se implementan: ver REPORTE) |
