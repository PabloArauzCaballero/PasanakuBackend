# Reporte — garantia sabe si un reclamo frena una restricción

> **AVANCE: 4 / 5 — 80,0 %.**

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h7`
- Peldaño: `VERIFIED` con servicios reales. No es `REGRESSION_VERIFIED`: falta el CI.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `cumplimiento` contesta solo sí o no, con permiso propio | `:servicios:cumplimiento:webTest --tests '*FrenoDeReclamoPacto*'` | PASS, 3 pruebas; sin el permiso en la semilla falla: 403 en vez de 200 |
| H1.S1.M2 | Cada consulta deja rastro; sin rastro no hay respuesta | suite de `cumplimiento` | PASS, 616 pruebas |
| H1.S2.M1 | `garantia` pregunta con su cuenta; lo que no se entiende frena | suite de `garantia` | PASS, 446 pruebas |
| H1.S3.M1 | Sin reclamo restringe (201); con reclamo o con `cumplimiento` apagado, no (422) | servicios levantados | PASS, [`evidencia/recorrido-real.txt`](./evidencia/recorrido-real.txt) |

## A medias
### H1.S2.M2 — El ensayo usa la cuenta real
- Qué anda: `h14.py` restringe con el rol `SERVICIO_GARANTIA` y sin permisos agregados; se lee sin errores de sintaxis.
- Qué no anda: nada conocido.
- Qué falta exactamente: ejecutarlo.
- Dónde quedó: esta rama.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| ninguno | — | — |

## Evidencia
- [`evidencia/recorrido-real.txt`](./evidencia/recorrido-real.txt)
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- CI. El ensayo `h14.py` completo, que necesita los 17 servicios: lo que cambia de él se recorrió a mano.

## Desvíos del plan
- ninguno

## Riesgos residuales
- Hoy nada llama a la restricción: con el permiso arreglado se puede restringir, pero no hay tarea ni pantalla que lo haga.

## Decisiones y ambigüedades
- El rastro usa el tipo `FICHA_PARTICIPANTE`, el más cercano de los que admite la tabla; la justificación dice para qué fue. Confirmar con R4.
- Quién dispara la restricción: la orquestadora se lo pregunta al usuario; queda fuera de este trabajo.
