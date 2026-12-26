> **AVANCE: 4 / 4 — 100 %.**

# Reporte — Segunda revisión de dinero de la última unión para TEST (R7)

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/r7-revision-20261225` (solo documentos)
- Peldaño de evidencia: `REGRESSION_VERIFIED` en los servicios de abajo. En TEST, sin verificar.
- **Veredicto: CONFORME de dinero para `61372503e8e27ffd5bebed323e63e96428a335df`, sujeto a la CI.**

El detalle de las condiciones reservadas se dio por mensaje directo y no está en este documento.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Los cambios de dinero, leídos | `git diff` entre las puntas | Sin hallazgos que frenen |
| H1.S1.M2 | Cinco servicios enteros sobre `50c9180b7`, con PostgreSQL real | `test`, `webTest`, `contractTest`, `integrationTest` | PASS: 4.449 pruebas, 0 fallas ([suites](evidencia/suites.txt)) |
| H1.S1.M3 | Ataques: operaciones cruzadas a la vez, la misma clave repetida, avisos repetidos, dependido que falla o se cuelga | pruebas propias, no versionadas | PASS: la plata, el pasivo y el mayor cierran al centavo |
| H1.S1.M4 | El commit final trae el mismo dinero que el probado | `git diff --stat` sobre los servicios de dinero, `plataforma`, `sql` y `contratos` | PASS: solo cambian dos catálogos generados |

## A medias
ninguna

## Pendiente
| Qué | Estado | Qué lo destraba |
|---|---|---|
| Visto de las semillas (corrida chica) | BLOQUEADO | La punta corregida de E13 |
| Lo de dinero que cambie en la corrida chica | TODO | La punta que anuncie E5 |
| Revisiones de PRODUCCIÓN | BLOQUEADO | Aviso de la orquestadora |

## Evidencia
- [suites.txt](evidencia/suites.txt): el conteo por servicio y tarea.
- `inversiones` (274 pruebas, con la saga) corrió en una unión anterior; su código es idéntico en el commit final.
- Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- `grupos` e `identidad` en el commit final: los corre F1.
- Los servicios levantados juntos, la app, el panel y la CI.
- TEST y PRODUCCIÓN.
- Parte de los ataques corrió sobre uniones anteriores con el mismo código de dinero, no sobre el commit final.

## Desvíos del plan
- Se agregó la revisión del día de La Paz en las semillas (`2a329924c`): sembrar de noche ya no deja vigencias para mañana y repetir el mismo día no agrega nada. Lo observado se dio por mensaje; falta revisar la respuesta de su dueña.
- Las suites corrieron sobre `50c9180b7`. Después entraron dos cambios que no tocan dinero; en lugar de repetirlas se comparó el código.

## Riesgos residuales
- Las condiciones del despliegue (orden de los servicios y pasos posteriores) están en manos de F1 y D1.

## Decisiones y ambigüedades
ninguna
