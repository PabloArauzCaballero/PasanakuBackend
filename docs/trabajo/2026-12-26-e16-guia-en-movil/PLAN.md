# Plan — La guía de procedimientos entra en el celular con cualquier fuente

- Fecha: 2026-12-26 · Repos afectados: pasanakubackend (`apps/backoffice`) · Predecesor: ninguno
- Base: 61372503e · Rama: `claude/e16-guia-en-movil-20261226`
- Resultado observable: la guía no se desplaza de costado en un celular aunque falte la fuente Inter.
- Kill-test: abrirla a 390 px con otra fuente y que la página mida más que la pantalla.

## Alcance
- IN: el estilo de la pantalla de la guía y su recorrido.
- OUT: los textos, y la aserción que ya existía.
- Ambigüedades registradas: ninguna.

## H1 — La guía entra en la pantalla
**CA:** Dada la guía a 390 o 320 px, cuando no está Inter, entonces no hay desplazamiento horizontal.
**DoD:** `visual-guia-procedimientos.e2e.ts` en verde.
**Estado:** HECHO

### H1.S1 — Estilo
**CA:** el mismo. **DoD:** el mismo. **Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Una ruta larga se corta en lugar de estirar la columna | exceso 0 a 390 y 320 px sin Inter | `npx playwright test visual-guia` → 8/0 | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se corta una palabra común | texto feo | solo se corta lo que no entra en la línea; capturas miradas |
