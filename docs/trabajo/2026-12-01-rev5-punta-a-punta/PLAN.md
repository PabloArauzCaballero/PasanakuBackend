# Plan — REV5 · revisión ultra estricta de `claude/mvp-ejec5-punta-a-punta` (cabeza `028bf0e2`)

- Fecha: 2026-12-02 · Repo: PasanakuBackend · Predecesor: EJEC5 (M-03 S2)
- Resultado observable: la orquestadora recibe un INFORME.md con veredicto por ítem (1–9) reproducido en un contenedor limpio, y hallazgos R5-NN con archivo:línea.
- Kill-test: si el stack o el recorrido no se pueden correr desde el repo en este contenedor, los ítems 1–6 quedan BLOCKED con su causa.

## Alcance
- IN: correr `despliegue/ensayos/ciclo_central_stack.sh` (con build) y `scripts/ciclo_central_recorrido.py` desde cero; reproducción mínima por API de B1; lectura de código para dobles, cuadre, correlationId, PII; informe.
- OUT: corregir código de producto o los guiones de EJEC5 (solo docs en esta rama).

## H1 — Revisión reproducida
| ID | Microtarea | CA | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Stack desde cero | 16/16 healthy | salida del guion en `evidencia/` | HECHO |
| H1.S1.M2 | Recorrido ×2 | tabla + rc | salidas en `evidencia/` | HECHO |
| H1.S1.M3 | Repro B1 por API (pago con periodo PROGRAMADO) | respuesta literal | curl/py en `evidencia/` | HECHO |
| H1.S1.M4 | Ítems 2–9 por lectura + runtime | veredicto por ítem | INFORME.md | HECHO |
| H1.S1.M5 | Informe + reporte + push + aviso | push ok | `git ls-remote` | HECHO |
| H2.S1.M1 | 2.ª vuelta (b67755c1): stack en clon limpio, recorrido ×2, inyección de fallo, X-Request-Id inválido | veredicto por R5-NN | `evidencia/v2/` + sección en INFORME | HECHO |
| H3.S1.M1 | 3.ª vuelta (25559c9e): clon limpio desde --bajar, recorrido ×2, dos mutaciones, .env ausentes, X-Request-Id, ci_pasos | veredicto por R5-NN | `evidencia/v3/` + sección en INFORME | HECHO |
