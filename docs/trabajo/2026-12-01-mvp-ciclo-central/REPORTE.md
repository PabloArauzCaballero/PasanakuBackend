# Reporte — Cierre del traspaso y MVP del ciclo central (orquestación por sesiones)

> **AVANCE: 2 / 24 — 8,3 %.**

- Fecha: 2026-12-01 · Plan: [PLAN.md](./PLAN.md) · Inventario: [INVENTARIO.md](./INVENTARIO.md) · Rama: `claude/nice-mayer-29szbv`
- Peldaño de evidencia alcanzado: orquestadora `RUNS` en lo documental (conciliación verificada con `plan_status.py`); backend, móvil y portal en `UNKNOWN` hasta que las ejecutoras y revisoras entreguen.
- Tablero de avance: https://claude.ai/artifact/A1YVXa6pX7moE85ki5zhXz (se alimenta de este PLAN.md con `avance_json.py`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S2.M1 | D-01: 13 planes/reportes del 21-11 al 01-12 conciliados con la CI real de sus PR (runs citados en cada reporte) | `python3 .claude/hooks/plan_status.py --json --root .` | PASS: `evidencia/plan-status-conciliacion.txt` |
| H1.S2.M3 | D-03/D-04: `TRASPASO.md`, `INVENTARIO.md` y `PEDIDO-AGENTE-VPS.md` del gobierno de usuarios traídos a la rama (solo vivían en `claude/modest-newton-4ckcid`); `PENDIENTES.md` apunta al inventario vigente | `git show --stat 8aa64aaea e3266406a` | PASS |

## A medias
### H1.S2.M2 — Planes malformados
- Qué anda: 7 planes renombrados de `H<n>.M<n>` a tres capas y 1 ID duplicado corregido (gu-a 16/16); `plan_status.py` ya los cuenta.
- Qué no anda: 7 planes siguen sin tabla de microtareas (`2026-11-21-plan-correcciones`, `tanda2-l1`, `tanda2-l2`, `tanda2-l3l5`, `tanda2-l4l6`, `2026-11-25-revocacion-kafka`, `2026-11-26-gu-f2`).
- Qué falta exactamente: decidir si se reconstruyen. Inventar microtareas a posteriori sería reescribir la historia; queda como deuda declarada.
- Dónde quedó: rama `claude/nice-mayer-29szbv`, commit `e3266406a`; solo documentos.

### H1.S1.M1–M7 y H2.S1.M1–M13 — En ejecución en sesiones
- Qué anda: 4 sesiones ejecutoras lanzadas con lotes de archivos disjuntos: EJEC-1 dinero (B-01, B-02), EJEC-2 seguridad/RLS (B-03..B-07), EJEC-3 móvil (ciclo completo, M-01 «Cobrar mi turno», M-04, M-06, F-01), EJEC-4 portal admin (M-02 entrega/desembolso, A-01, ciclo).
- Qué no anda: todavía no hay entregas; nada de esto está verificado.
- Qué falta exactamente: (1) recibir el aviso de cada ejecutora; (2) lanzar una sesión revisora ultra estricta por rama; (3) devolver hallazgos a la ejecutora si hay FAIL; (4) EJEC-5 para M-03 (punta a punta por API) cuando se libere un lugar; (5) consolidar ramas y reportes aquí.
- Dónde quedó: ramas `claude/mvp-ejec{1..4}-*` (las crean las sesiones).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H2.S1.M14 (M-03) | TODO | Lugar libre (máx. 4 sesiones a la vez) → EJEC-5 |
| C7 P-01..P-08 | fuera de alcance (Pablo) | Acceso a TEST/VPS, credenciales, hardware, Dependabot, merges, proveedor real (ver INVENTARIO) |

## Evidencia
```text
$ python3 .claude/hooks/plan_status.py --json --root .   (filtrado)
2026-11-24-contrato-caso-y-parametros           8/8
2026-11-25-gu-f                                12/13
2026-11-26-pasarela-hexagonal                  12/12
2026-11-30-gu-f4                                8/8
GLOBAL {'total': 1975, 'hechas': 1579, 'porcentaje': 79.9}
```
Detalle completo en `evidencia/plan-status-conciliacion.txt`. CI por PR: verificado con `gh api repos/.../commits/<sha>/check-runs` (todas las cabezas con «Los cinco corredores» success, salvo #540 cancelada, cubierta por #547).

## No cubierto
- Nada del ciclo central está ejercitado todavía por esta orquestadora; el mapa del ciclo está en peldaño DISCOVERED.
- No se verificó la sincronía del repo `PasanakuFrontend` (espejo); el descubrimiento indica que está desfasado (M-07).

## Desvíos del plan
- El primer pedido fue «verificar el MVP»; el usuario reorientó a «inventariar, catalogar, sesiones ejecutoras y revisoras, la orquestadora junta» con foco en móvil y portal admin. El plan se rehízo así.
- La instalación de skills se cerró aparte (`2026-12-01-skills-marketing-ux`).

## Riesgos residuales
- Sin Android SDK en la nube: la app se verifica como Flutter web en Chromium; F-02 (firma de release) y los recorridos AVD quedan para Pablo.
- Las ejecutoras de móvil y portal construyen la entrega en paralelo contra el mismo contrato de `entregas`; un defecto del contrato lo verán las dos.

## Decisiones y ambigüedades
- «MVP listo» = ciclo central demostrable de punta a punta contra el doble de pasarela (no hay proveedor real, P-15). Confirmar con Pablo/Justin.
- gu-f H2.S1.M3 DESCARTADO por la orquestadora (la condición «mientras #516 no esté en dev» nunca se dio).
- Monorepo canónico = PasanakuBackend; PasanakuFrontend se trata como espejo (M-07, decide Pablo).
