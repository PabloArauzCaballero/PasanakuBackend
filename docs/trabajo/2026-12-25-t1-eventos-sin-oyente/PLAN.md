# Plan — Ningún evento se emite sin que alguien lo escuche o se explique por qué (T1)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend · Predecesor: `2026-12-25-t1-colas-muertas-que-faltan`
- Resultado observable: el CI falla si aparece un evento sin oyente, o un oyente de algo que nadie emite, sin declarar.
- Kill-test: renombrar un evento. Si el control no falla, no vigila nada.

## Alcance
- IN: `scripts/verificar_eventos_sin_oyente.py`, su declaración y su paso en el CI.
- OUT: escribir los oyentes que faltan (cada dueña los suyos).
- Ambigüedades registradas: ninguna. La orquestadora aprobó las dos listas y la base que solo baja.

## H1 — Control en el CI
**CA:** Dado un evento nuevo sin oyente ni declaración, cuando corre el CI, entonces falla y dice qué hacer.
**DoD:** autotest y control en verde; en rojo con un evento renombrado y con un oyente perdido. **Estado:** HECHO

### H1.S1 — Guion, declaración y paso
**CA:** el del hito. **DoD:** los de cada fila. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | El control, con autotest de los tres niveles | correcto, límite e inválido | `python3 scripts/verificar_eventos_sin_oyente.py --self-test` | HECHO |
| H1.S1.M2 | La declaración de hoy, sin motivos inventados | 12 informativos con fuente, 63 huecos declarados, 148 sin revisar | `python3 scripts/verificar_eventos_sin_oyente.py` → salida 0 | HECHO |
| H1.S1.M3 | Corre en el CI | paso 6b5 | `.github/workflows/ci.yml` | HECHO |
