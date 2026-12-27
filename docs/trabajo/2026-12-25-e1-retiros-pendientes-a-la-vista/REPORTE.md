> **AVANCE: 3 / 3 — 100 %.**

# Reporte — Tesorería ve los retiros que esperan

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h31` (sobre #1113)
- Peldaño: `TESTED`, por HTTP dentro del servicio, con PostgreSQL y el rol real de la base.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `GET /contabilidad/retiros-pendientes`: del que más espera al más nuevo, con sus horas, de a páginas. Una persona recibe 403 | `*CU11RetirosPendientes*` | PASS |
| H1.S1.M2 | El retiro de un negocio aparece al pedirse, sigue mientras lo tiene el banco y deja de verse al pagarse | `*CU149RetiroALaVista*` | PASS |
| H1.S1.M3 | Regresión de `nucleo-financiero` y `auditoria`, y barrido del repo | cinco corredores, `testBarrido` | 0 fallas |

## A medias
ninguna

## Pendiente
ninguna de este plan. Fuera de él: la pantalla (E6) y que los de negocio salgan hacia el banco (#1125, PRODUCCIÓN).

## Dinero (regla 91.6)
Es solo lectura: no hay asientos, reversa ni redondeo. El importe es el neto guardado en la orden.

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Que alguien vea los retiros de otros, o a quién y adónde van |
| Control | Exige AUDITORIA_LEER; la respuesta no trae nombres, cuentas ni destino |
| Prueba | El 403 de una persona y la búsqueda de esos datos en la respuesta |
| Riesgo residual | La lectura no deja rastro por persona, porque no trae datos de ninguna |

## Evidencia
[evidencia/pruebas.txt](./evidencia/pruebas.txt). Sin cambio visual.

## No cubierto
- Con los servicios reales y en TEST.

## Desvíos del plan
- La primera regresión falló en `CU149RetiroALaVistaTest`: la prueba contaba también los retiros que dejan otras pruebas en la misma base. Se corrigió la prueba, sin tocar el servicio.

## Riesgos residuales y deuda
- Hasta que entre #1125, un retiro de negocio se ve esperando y nadie lo manda solo.

## Decisiones y ambigüedades
ninguna
