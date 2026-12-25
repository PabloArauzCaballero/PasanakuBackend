# Reporte — Las pruebas del chat de la app corren en el CI

> **AVANCE: 2 / 2 — 100 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e5-soporte-20261225-h7`
- Peldaño de evidencia alcanzado: `TESTED` en local. En el CI lo confirma el propio PR.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `test:front` corre también `conversaciones`, `notificaciones` y `dominio` | `yarn test:front` en `apps/movil` | 1998 en verde |
| H1.S1.M2 | Una carpeta de pruebas sin listar, o una listada que ya no existe, lo hace fallar | crear y renombrar una carpeta | sale con 1 y la nombra |

## A medias
ninguna

## Pendiente
ninguna

## Evidencia
[evidencia/corridas.txt](./evidencia/corridas.txt). Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- `test/web` (dos archivos, solo en navegador), `test/rendimiento` y `test/e2e_local` siguen sin correr en el CI. Ahora figuran en la lista de lo que corre aparte, con el motivo. Que nadie corra `test/web` es un hueco conocido.

## Desvíos del plan
ninguno

## Riesgos residuales
- El trabajo de frontend tarda un poco más: 275 pruebas del chat tomaron 28 s en local.

## Decisiones y ambigüedades
ninguna
