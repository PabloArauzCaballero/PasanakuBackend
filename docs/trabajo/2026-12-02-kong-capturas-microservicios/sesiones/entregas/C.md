# Entregas — Lote C (inventario de microservicios, solo lectura)

- Rama: `claude/kong-c-inventario` desde `origin/pablo/plataforma/kong-capturas-microservicios` (ver Desvíos).
- Rol: `sesiones/EJECUTOR.md` · Lote: `sesiones/lote-C.md`.

| ID | Microtarea | Estado | DoD (comando) | Evidencia |
|---|---|---|---|---|
| H4.S1.M1 | Matriz contextos × servicios → `inventario/matriz.md` | HECHO — 412/412 tablas del modelo con dueño; 413/413 de `sql/` con dueño; 1 diferencia listada (`identidad.borrador_onboarding`, fuera del `.puml`); 396 operaciones, ningún prefijo con dos dueños. Peldaño `DISCOVERED` (solo lectura, nada ejecutado en runtime) | `python3 -I docs/trabajo/2026-12-02-kong-capturas-microservicios/evidencia/H4.S1.M1-recolector.py` → tabla de conteo TOTAL 412 esperado / 413 sql, `exit=1` por la diferencia listada | `evidencia/H4.S1.M1.txt`, `evidencia/H4.S1.M1-recolector.py` |
| H4.S1.M2 | Propuesta de división | EN CURSO — falta escribir `inventario/propuesta.md` | revisión de completitud de `inventario/propuesta.md` | `evidencia/H4.S1.M2.txt` |
| H4.S1.M3 | Aprobación de Pablo | `DECISION_REQUIRED` — no es de este lote | — | — |
