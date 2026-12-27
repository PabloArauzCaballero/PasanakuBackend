# Reporte — Una prueba que recorre todos los destinos de la app

> **AVANCE: 3 / 3 — 100 %.**
>
> Actualizado el 2026-12-27: destinos_vivos, destinos_de_enlaces y pantalla_baja: 26 pruebas en verde. Las secciones de abajo describen el estado anterior; el detalle vigente está en [el reporte del cierre](../2026-12-27-cierre-ramas/REPORTE.md).

- Fecha: 2026-12-26 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e4-app-marketplace-20261225-h21`
- Peldaño de evidencia alcanzado: `TESTED`

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | La prueba lee los destinos del código y los resuelve con el enrutador real | `flutter test test/unidad/destinos_vivos_test.dart` | 2 de 3 en verde; la tercera marca `/pasanaku` |
| H1.S1.M2 | El final de la baja vuelve al perfil | la misma, y `pantalla_baja_test.dart` | PASS |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M3 | BLOQUEADO | Que se suba la 224 (E8) |

## Evidencia
Ver [`evidencia/prueba.txt`](./evidencia/prueba.txt). Sin cambio visual.

## No cubierto
- Destinos armados con variables de paso (por ejemplo, el `volver` del ingreso).

## Desvíos del plan
ninguno

## Riesgos residuales
- Hoy nadie llega al final de la baja: el servidor todavía no la ofrece.

## Decisiones y ambigüedades
- No se fusiona antes que la 224.
