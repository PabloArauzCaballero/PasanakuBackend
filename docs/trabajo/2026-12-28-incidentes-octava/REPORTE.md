# Reporte — Aviso a los afectados por un incidente, unido a la octava

> **AVANCE: 4 / 4 — 100 %.**

> **SUPERADO (2026-12-29).** Sus cifras son de otra base (la séptima antes de unirse) y no valen para la octava. Lo vigente está en
> [`../2026-12-27-cierre-links/REPORTE.md`](../2026-12-27-cierre-links/REPORTE.md). El parche `incidentes-8ebd8b2a55.patch` ya
> está aplicado y se borró del árbol (queda en la historia); la regla quedó como R-SEG-34.

- Fecha: 2026-12-28 · Plan: [PLAN.md](./PLAN.md) · Peldaño: VERIFIED_FUNCTIONAL (sin CI; sin recorrido con todos los servicios juntos)

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1-M4 | El bloque de `47ec380b93..7296e26ce8` sobre la séptima | ver Evidencia | PASS en lo propio |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| — | ninguna del bloque | — |

## Evidencia
```text
contractTest, spotlessCheck, testBarrido; notificaciones test/webTest; cumplimiento test/integrationTest: verdes
cumplimiento webTest: 35 fallas, las mismas clases y cantidades que en la base sin este cambio
  con un doble temporal de CU143DecidirCoincidencia (no confirmado) quedan 4, todas de CribadosDecisionWebTest, como en la base
backoffice: typecheck y lint OK · ng test 427 archivos, 2847 pruebas · playwright aviso-a-afectados 7/7
esquema_sobre_base_existente.sh: dos caminos, dos veces, sin perder filas
verificar_* y límites de compose: sin fallas
```
- Capturas: miradas avisando 390 claro y fallidos 1440 oscuro; no se versionan.

## No cubierto
Recorrido con `cumplimiento`, `notificaciones` y Kafka juntos en procesos separados; app móvil; CI.

## Desvíos del plan
Se aplicó la diferencia completa en un solo commit en vez de diez: los choques eran los mismos en todos.

## Riesgos residuales
Las 35 pruebas web en rojo de la base tapan la matriz de permisos de `cumplimiento` hasta que se arreglen.

## Decisiones y ambigüedades
- Permiso nuevo `INCIDENTE_AFECTADOS_GESTIONAR` para RESPONSABLE_SEGURIDAD y OFICIAL_CUMPLIMIENTO, los dos cargos del diseño
  original. A confirmar con el responsable de seguridad.
- `notificarTitulares` sigue abriéndolo solo `INCIDENTE_TITULARES_NOTIFICAR` (RESPONSABLE_SEGURIDAD), como decidió la línea actual.
- Contrato de `cumplimiento` 4.1.0. Despliegue: esquema y semillas, después `cumplimiento` y `notificaciones`, después backoffice.
