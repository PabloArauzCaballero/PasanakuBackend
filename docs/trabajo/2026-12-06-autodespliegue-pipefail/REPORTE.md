> **AVANCE: 3 / 3 — 100,0 %.**

# Reporte — El autodespliegue de TEST salteaba Kong y los fronts en commits grandes

- Fecha: 2026-12-06 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/sync-dev-a-test-20261206b` (PR #694)
- Peldaño de evidencia alcanzado: `TESTED` para la función corregida (corrida en el host con la lista real); despliegue `VERIFIED` en TEST (551ffc8).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `TODO_O` y la condición troncal sin `echo \| grep -q` bajo `pipefail` | función corregida sobre `git diff --name-only ade64a955 69fa42bb1` en el host | PASS — `evidencia/correccion.txt` (kong SI ×3, control negativo NO) |
| H1.S1.M2 | Guion corregido instalado en el host desde `origin/test` y marca en ade64a955 | `cmp` contra `git show origin/test:…` | PASS — iguales; temporizador activo · `evidencia/instalacion.txt` |
| H1.S1.M3 | La corrida de 551ffc8 reconstruyó y desplegó los fronts; Kong enruta conversaciones | `curl -o /dev/null -w '%{http_code}'` | PASS — 401 sin sesión; web/app/backoffice 200 · `evidencia/despliegue-551ffc8.txt` |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
- `evidencia/despliegue-551ffc8.txt` — corrida «listo en 551ffc8», imágenes, códigos HTTP y 0 DLT en notificaciones.
- `evidencia/reproduccion.txt` — guion original: `NO` tres veces con la coincidencia en la línea 333 de 1735.
- `evidencia/correccion.txt` — guion corregido: `SI` en kong, backoffice y troncal; `NO` en el control negativo.

## No cubierto
- El guion entero no se corrió todavía con la corrección: solo la función y la condición troncal, aisladas, con la lista real.

## Desvíos del plan
ninguno

## Riesgos residuales
- `aportaya.backoffice.test.arauzsoftware.com` responde 503 (dominio alterno del backoffice); el dominio sslip responde 200. Fuera del alcance de este trabajo, anotado.

## Decisiones y ambigüedades
- La corrección viaja en el PR de sincronización #694 y no en un PR aparte, para que llegue a `test` en la misma tanda. Vuelve a `dev` con el merge de `test` en `dev` que ya estaba previsto.
