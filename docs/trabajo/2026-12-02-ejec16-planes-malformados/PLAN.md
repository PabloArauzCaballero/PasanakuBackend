# Plan — EJEC-16 · normalizar los 7 planes malformados de 2026-11-2x (D-02)

- Fecha: 2026-12-02 · Repos afectados: PasanakuBackend (solo `docs/trabajo/2026-11-2*/PLAN.md`) · Predecesor: [../2026-12-01-mvp-ciclo-central/PLAN.md](../2026-12-01-mvp-ciclo-central/PLAN.md) fila H1.S2.M2 (D-02)
- Rama: `claude/mvp-ejec16-planes-malformados` (desde `origin/claude/nice-mayer-29szbv`)
- Resultado observable: `python3 .claude/hooks/plan_status.py --json` no reporta ningún plan de 2026-11-2x como `malformado`.
- Kill-test: el mismo comando lista algún `docs/trabajo/2026-11-2*/PLAN.md` con `"malformado": true`.

## Alcance
- IN: los 7 PLAN.md que `plan_status.py --json` marcó malformados el 2026-12-02 (lista en H1.S1).
  Cambio de forma: encabezados `## H<n>` / `### H<n>.S<n>` y tabla de microtareas con CA, DoD y estado.
- OUT: código, hooks, la carpeta `2026-12-01-mvp-ciclo-central`, otros planes (incluido el malformado de 2026-10-02), los REPORTE.md de los planes viejos.
- Regla de estados: se conserva el estado declarado sólo si su REPORTE/evidencia lo respalda; sin evidencia de cierre → `A MEDIAS` o `TODO`, nunca `HECHO`. `EN CURSO` heredado se pasa a `A MEDIAS` (regla 00 §5.5).
- Ambigüedades: ver REPORTE.md, sección «Decisiones y ambigüedades». A confirmar con Pablo.

## H1 — 0 planes malformados en 2026-11-2x
**CA:** Dado el árbol de la rama, cuando se corre `plan_status.py --json`, entonces ningún plan de 2026-11-2x figura malformado y ningún estado HECHO carece de evidencia.
**DoD:** salida de `plan_status.py --json` filtrada pegada en REPORTE.md · un commit + push por plan.
**Estado:** HECHO

### H1.S1 — Normalizar cada plan
**CA:** cada PLAN.md listado parsea con microtareas y estados reconocidos.
**DoD:** `python3 .claude/hooks/plan_status.py --path <plan> --json` → `"malformado": false`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Normalizar `2026-11-25-revocacion-kafka/PLAN.md` | parsea sin razones | `plan_status.py --path … --json` → malformado false (salida: `3 {HECHO: 3} False []`) | HECHO |
| H1.S1.M2 | Normalizar `2026-11-26-gu-f2/PLAN.md` | idem | idem (salida: `3 {A MEDIAS: 3} malformado= False []`) | HECHO |
| H1.S1.M3 | Normalizar `2026-11-21-tanda2-l1/PLAN.md` | idem | idem (salida: `20 {TODO: 3, HECHO: 12, A MEDIAS: 4, DESCARTADO: 1} malformado= False []`) | HECHO |
| H1.S1.M4 | Normalizar `2026-11-21-tanda2-l2/PLAN.md` | idem | idem (salida: `22 {TODO: 3, HECHO: 12, A MEDIAS: 7} malformado= False []`) | HECHO |
| H1.S1.M5 | Normalizar `2026-11-21-tanda2-l3l5/PLAN.md` | idem | idem (salida: `29 {TODO: 13, HECHO: 11, A MEDIAS: 5} malformado= False []`) | HECHO |
| H1.S1.M6 | Normalizar `2026-11-21-tanda2-l4l6/PLAN.md` | idem | idem (salida: `30 {TODO: 12, HECHO: 15, A MEDIAS: 3} malformado= False []`) | HECHO |
| H1.S1.M7 | Normalizar `2026-11-21-plan-correcciones/PLAN.md` | idem | idem (salida: `70 {TODO: 63, BLOQUEADO: 7} malformado= False []`) | HECHO |

### H1.S2 — Cierre
**CA:** queda constancia de la verificación global.
**DoD:** `plan_status.py --json` pegado en REPORTE.md.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H1.S2.M1 | Correr `plan_status.py --json` global y pegar el filtro de 2026-11-2x | 0 malformados de 2026-11-2x | `plan_status.py --json` → filtro vacío (salida: `malformados 2026-11-2x DESPUES: 0 []`, `evidencia/plan_status-antes-despues.txt`) | HECHO |
| H1.S2.M2 | Escribir REPORTE.md (regla 40) | tres secciones + avance en primera línea | `plan_lib.secciones_faltantes` → `[]` | HECHO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Subir el avance de un plan viejo por re-leer estados | Reporte inflado | Sólo HECHO con evidencia citada; ante duda A MEDIAS |
| Planes de prosa con IDs no estándar (F2.M1, etc.) | Conteo erróneo | Mapear a H<n>.S<n>.M<n> y conservar el ID original en el título |
