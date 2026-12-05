# Reporte — Skills de marketing/UX faltantes de coreyhaines31/marketingskills

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/nice-mayer-29szbv` (ambos repos)
- Peldaño de evidencia alcanzado: `RUNS` (la verificación estática de la bóveda pasa; una skill no tiene otro comportamiento observable que su carga)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | 8 skills (popups, paywalls, pricing, site-architecture, ab-testing, customer-research, churn-prevention, offers) en `.claude/skills` y `.agents/skills` de ambos repos, sin `evals/` | `ls` | PASS; el harness las lista como disponibles |
| H1.S1.M2 | Filas en `.claude/skills/README.md` con origen, MIT y SHA `68882ca594fc09dccb6385118df4b06ded66a26e` | `python3 scripts/verificar_boveda.py` | PASS: «índice de skills completo (299 skills)», «TODO OK» (`evidencia/boveda-despues.txt`) |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
```text
$ python3 scripts/verificar_boveda.py
  OK    · índice de skills completo (299 skills)
  OK    · ningún wikilink roto en las skills
TODO OK
```

## No cubierto
- No se revisó línea por línea que el consejo de cada skill (SaaS, en inglés) encaje con AportaYa; el README declara que reglas, CLAUDE.md y tokens ganan.

## Desvíos del plan
ninguno

## Riesgos residuales
- Las 10 skills instaladas el 2026-10-21 difieren de la versión actual del upstream; no se actualizaron (upgrade no pedido).

## Decisiones y ambigüedades
- Se instalaron solo las 8 de criterio UX/UI; las ~32 restantes son de canales de adquisición. Confirmar con Justin/Pablo si quieren el repo entero.
