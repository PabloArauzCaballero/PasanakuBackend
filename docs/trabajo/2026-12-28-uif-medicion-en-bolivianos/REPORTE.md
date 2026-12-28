> **AVANCE: 2 / 5 — 40 %.** Trabajo detenido por orden de la coordinación, a medio bloque.

# Reporte — medición UIF de operaciones en bolivianos

- Fecha: 2026-12-28 · [PLAN.md](./PLAN.md) · Rama: `claude/f1-cierre-erp-20261227`
- Peldaño: `TESTED` para lo traído.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Con solo la fila de la carga diaria, una operación en bolivianos se mide (`cbebc16472`) | `:servicios:cumplimiento:test` y `integrationTest` | BUILD SUCCESSFUL |
| H1.S1.M2 | Cotización manual pedida y autorizada por dos personas (`226a701d16`) | `test`, `integrationTest`, `contractTest` de `tarifas`; `test` e `integrationTest` de `cumplimiento` | BUILD SUCCESSFUL |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | TODO | Traer `fa39aa18b6` y `6d312fdf88` |
| H1.S1.M4 | TODO | Traer `c83281fa9c`, `19cf8138e3` y `b92081eee3` |
| H1.S1.M5 | TODO | Suites completas y verificadores después de lo anterior |

## Evidencia
Salida de Gradle de las corridas de arriba: `BUILD SUCCESSFUL`. Capturas: ninguna, sin pantallas traídas.

## No cubierto
Las colecciones de Postman regeneradas en `d6be64906` no se volvieron a probar. Backoffice sin correr.

## Desvíos del plan
Ninguno salvo la detención.

## Riesgos residuales
La vigencia de 5 días de la cotización es provisoria hasta que la fije Cumplimiento. La base cambia: tabla de cotización
manual y columnas nuevas en la medición; `tarifas` pasa a 6.7.0.

## Decisiones y ambigüedades
- **Coordinación:** pidió abrir un PR en borrador hacia `dev`; no se abrió sin autorización del dueño de esta sesión.
