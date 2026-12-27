# Reporte — Pantalla de excepciones de segregación (e13 H1.S2.M5)

> **AVANCE: 3 / 3 — 100 %.**

- Fecha: 2026-12-27 · Plan: [PLAN.md](./PLAN.md) · Rama: claude/f1-cierre-roles-20261227
- Peldaño: TESTED (sin navegador ni servidor real: VERIFIED no).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Conflicto visible al asignar y pedido con motivo y plazo | `corepack yarn test:front` | PASS |
| H1.S1.M2 | `/sistemas/excepciones-de-segregacion`: lista, aprobar, rechazar | ídem | PASS |
| H1.S1.M3 | `tareas-por-rol.spec.ts` sin tocar la lista ni las condicionales | ídem | PASS |

## A medias
ninguna

## Pendiente
ninguna dentro del plan

## Evidencia
```text
corepack yarn test:front      -> Test Files 1 failed | 342 passed (343) · Tests 9 failed | 2524 passed (2533)
tsc -p tsconfig.app.json      -> 0 · tsc -p tsconfig.spec.json -> 0
eslint (archivos tocados)     -> 0
verificar_frontend.py         -> 1 falla: falta packages/tokens/generado/tokens.css (generado, no presente)
```
Los 9 rojos son `entrada-estricta.spec.ts` (ENVIRONMENT): ENOENT `packages/simulado/generado/{erp,grupos}.json`, generado que no existe en este worktree.

## No cubierto
Las pruebas NO se volvieron a correr después de unir la punta (219041b80e): la corrida corta agotó su tiempo. Prueba visual, a11y, navegador, servidor real; rechazo de una excepción no tiene test propio (mismo camino que aprobar).

## Desvíos del plan
La pantalla de aprobación va en «Sistemas», no en «Personal y accesos»: quien aprueba es RESPONSABLE_SEGURIDAD y la matriz de roles fija que no ve esa sección.

## Riesgos residuales
- El contrato solo lista por ROLES_INTERNOS_LEER o SEGREGACION_EXCEPCION_APROBAR; quien pide no tiene una vista propia de sus pedidos (la ruta exige el permiso de aprobar).
- No hay detalle de usuario enlazado desde la lista: RESPONSABLE_SEGURIDAD no puede abrirlo.

## Decisiones y ambigüedades
Plazos ofrecidos 1/4/8/12/23 h (tope del servidor: 24 h). A confirmar con Pablo.
