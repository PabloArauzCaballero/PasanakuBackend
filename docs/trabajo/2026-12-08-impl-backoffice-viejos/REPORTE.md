# Reporte — Implementar lo abierto en siete planes del backoffice

> **AVANCE: 2 / 4 — 50,0 %.**

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl-backoffice-viejos-20261208`
- Peldaño de evidencia: `TESTED` en `packages/ui` (unitarias); `WRITTEN`/sin tocar en `servicios/*`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `EstadoDePantalla.explicacionVacio` (por defecto `''`, sin cambio visual en consumidores) | `yarn ng test --watch=false --include='src/estado-de-pantalla/*.spec.ts' --include='src/estado-vacio/*.spec.ts'` (en `packages/ui`) | 4 archivos / 29 tests PASS · `docs/trabajo/2026-10-24-backoffice-correccion-y-atlas/evidencia/impl-2026-12-08/ui-estado-de-pantalla.txt` |
| H1.S1.M4 | 11 filas BLOQUEADAS por TEST/pila → A MEDIAS (tableros ×6, plan 24 ×4, catálogo ×1) | `python3 .claude/hooks/plan_status.py --root .` | sin BLOQUEADO por TEST en esos planes |

## A medias
### H1.S1.M2 — Textos de vacío (H3.S3.M1 del plan 24)
- Qué anda: el componente acepta el porqué; spec verde.
- Qué no anda: ~49 sitios siguen sin explicación (`evidencia/impl-2026-12-08/vacios-sin-explicacion.txt`, auditor con detección de comillas).
- Qué falta exactamente: redactar porqué + acción por pantalla (requiere ver cada pantalla) y un spec que recorra los templates y falle si falta.
- Dónde quedó: rama citada; compila y pasa el spec de `packages/ui`.

### H1.S1.M3 — POST `GOBIERNO_SESIONAR` (H9.S1.M4 del carril A)
- Qué anda: el CU94, el permiso sembrado y su test existen.
- Qué no anda: no hay ruta HTTP; no se escribió porque no se puede compilar aquí.
- Qué falta exactamente: ruta con `Idempotency-Key` + `@Permiso("GOBIERNO_SESIONAR")`, reintento que devuelve el acta ya levantada, test web de autorización negativa, regenerar contratos.
- Dónde quedó: sin tocar. Sin Docker ni PostgreSQL, Gradle no genera jOOQ.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.S4.M1, H7.S5.M1 (carril A) | BLOQUEADO (DECISION_REQUIRED) | Negocio: ¿vencer = expirar o escalar, y quién resuelve (D-15)? Seguridad: catálogo de finalidades (A-8) |
| H2.S2.M1 (arenas) | BLOQUEADO (DECISION_REQUIRED) | Pablo: ¿entran el endpoint por etapa y el resumen de cierre de grupo? |
| H2.S2.M2 (recorrido-real-local) | A MEDIAS | Corrida con stack y dispositivos (Mac de Pablo) |
| Escáner 5 caras | sin TODO real (el `TODO=1` del parser viene de texto «TODO OK») | — |

## Evidencia
`docs/trabajo/2026-10-24-backoffice-correccion-y-atlas/evidencia/impl-2026-12-08/`

## No cubierto
Servicios Java (no compilados ni corridos); e2e; consumidores de `EstadoDePantalla` fuera de `packages/ui`; lint y `yarn test:front` del backoffice.

## Desvíos del plan
`git checkout -- gradlew.bat` en el clon principal fue denegado; se usó un worktree.

## Riesgos residuales
Las 11 filas pasadas a A MEDIAS siguen sin verificarse contra TEST.

## Decisiones y ambigüedades
- Menú lateral fijo/sin «Inicio»/≤8 pestañas: ya cumplido, confirmado por spec; no se tocó.
- No se levantó PostgreSQL local (la sesión prohíbe servidores).
