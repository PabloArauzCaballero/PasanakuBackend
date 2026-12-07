> **AVANCE: 1 / 3 — 33,3 %.**

# Reporte — El autodespliegue de TEST salteaba Kong y los fronts en commits grandes

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/sync-dev-a-test-20261206b` (PR #694)
- Peldaño de evidencia alcanzado: `TESTED` para la función corregida (corrida en el host con la lista real); el despliegue sigue pendiente.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `TODO_O` y la condición troncal sin `echo \| grep -q` bajo `pipefail` | función corregida sobre `git diff --name-only ade64a955 69fa42bb1` en el host | PASS — `evidencia/correccion.txt` (kong SI ×3, control negativo NO) |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M2 | TODO | que el PR #694 entre a `test`; recién ahí se instala desde `git show origin/test:despliegue/host/reconstruir-si-cambio.sh` (el guion corre como root: nunca se instala desde una rama sin mergear) |
| H1.S1.M3 | TODO | el despliegue de la tanda de #694 con `ultimo-construido` apuntando a ade64a955 |

## Evidencia
- `evidencia/reproduccion.txt` — guion original: `NO` tres veces con la coincidencia en la línea 333 de 1735.
- `evidencia/correccion.txt` — guion corregido: `SI` en kong, backoffice y troncal; `NO` en el control negativo.

## No cubierto
- El guion entero no se corrió todavía con la corrección: solo la función y la condición troncal, aisladas, con la lista real.

## Desvíos del plan
ninguno

## Riesgos residuales
- Hasta el próximo despliegue, TEST corre con Kong del 2026-12-05 (sin `/api/v1/conversaciones`) y 8 servicios con `plataforma/` anterior a #684.

## Decisiones y ambigüedades
- La corrección viaja en el PR de sincronización #694 y no en un PR aparte, para que llegue a `test` en la misma tanda. Vuelve a `dev` con el merge de `test` en `dev` que ya estaba previsto.
