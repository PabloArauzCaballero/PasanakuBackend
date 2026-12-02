# Plan — Skills de marketing/UX faltantes de coreyhaines31/marketingskills

- Fecha: 2026-12-01 · Repos afectados: PasanakuBackend, PasanakuFrontend (espejo de `.claude/skills` y `.agents/skills`) · Predecesor: instalación de 10 skills del 2026-10-21 (`docs/trabajo/2026-10-21-rediseno-bancario`)
- Resultado observable: el agente puede cargar 8 skills más de criterio UX/UI (popups, paywalls, pricing, site-architecture, ab-testing, customer-research, churn-prevention, offers), con procedencia registrada.
- Kill-test: `python3 scripts/verificar_boveda.py` marca rojo «índice de skills completo» o «frontmatter de cada skill coincide con su carpeta».

## Alcance
- IN: copiar `SKILL.md` + `references/` de las 8 skills (sin `evals/`, igual que la instalación previa) a `.claude/skills/` y `.agents/skills/` de ambos repos; filas nuevas en `.claude/skills/README.md` con origen, licencia MIT y SHA `68882ca594fc09dccb6385118df4b06ded66a26e`.
- OUT: actualizar las 10 skills ya instaladas a la versión nueva del upstream (difieren; sería un upgrade no pedido, se anota). Las ~32 skills restantes del repo (ads, cold-email, sms, seo, etc.): son de adquisición/canales, no de diseño UX/UI.
- Ambigüedades: el pedido fue «instalalas para que sepas diseñar mejor»; supuesto: solo las que aportan criterio de UX/UI de producto. Confirmar con quien pidió (Justin/Pablo) si quieren el repo entero.

## H1 — Skills instaladas y registradas
**CA:** Dado el repo, cuando se listan las skills, entonces las 8 nuevas aparecen con procedencia y el verificador de la bóveda sigue en verde.
**DoD:** `python3 scripts/verificar_boveda.py` sin fallos nuevos en ambos repos.
**Estado:** HECHO

### H1.S1 — Copia e índice
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Copiar las 8 skills a `.claude/skills` y `.agents/skills` (ambos repos) | las 8 carpetas existen con `SKILL.md` | `ls` de las 8 → presentes | HECHO |
| H1.S1.M2 | Filas en el README de skills con procedencia y SHA | el índice coincide con las carpetas | `python3 scripts/verificar_boveda.py` → «índice de skills completo» OK | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Las skills son de SaaS en inglés y pueden chocar con reglas/tokens | consejo fuera de contexto | el README declara que son oficio: ganan reglas, CLAUDE.md y tokens |
