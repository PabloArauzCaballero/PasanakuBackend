# Plan — Registrar las decisiones de Pablo del 2026-12-08

- Fecha: 2026-12-08 · Repos afectados: PasanakuBackend (docs) · Predecesor: cierre-planes-obsoletos
- Resultado observable: las filas `DECISION_REQUIRED` tienen una decisión citable en el repo.
- Kill-test: buscar en DECISIONES.md una de las 20 preguntas sin respuesta.

## Alcance
- IN: DECISIONES.md; protección de rama en dev.
- OUT: implementar las decisiones (lo hacen las sesiones Impl3).

## H1 — Decisiones registradas
**CA:** Dada cada pregunta respondida, cuando se busca en DECISIONES.md, entonces aparece con su fila.
**DoD:** `grep -c '^| D' DECISIONES.md` → 20 · protección leída por API.
**Estado:** HECHO

### H1.S1 — Registro
**CA:** 20 decisiones y la protección aplicada. **DoD:** comandos abajo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Escribir DECISIONES.md | 20 filas D1–D20 | `grep -c '^\| D' DECISIONES.md` → 20 | HECHO |
| H1.S1.M2 | Exigir CI en dev | 10 checks obligatorios | `gh api …/branches/dev/protection --jq '.required_status_checks.contexts\|length'` → 10 | HECHO |
