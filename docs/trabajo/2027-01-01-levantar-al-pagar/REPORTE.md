# Reporte — levantar la restricción al pagar

> **AVANCE: 3 / 4 — 75 %.** (falta la CI del PR al momento de escribir)

- Fecha: 2027-01-01 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-levantar-al-pagar-20270101`
- Peldaño: `TESTED` (pruebas dirigidas contra PostgreSQL real local).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1–M2 | El abono que salda la deuda levanta la restricción, una sola vez | `./gradlew :servicios:garantia:integrationTest --tests '*CU27*'` | BUILD SUCCESSFUL |
| H1.S1.M3 | Criterios de CU-27 cubiertos | `python3 scripts/verificar_criterios.py` | Sin divergencias |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S1.M4 | TODO | la CI del PR |
| Cerrar el expediente cuando se paga tarde | BLOQUEADO (`DECISION_REQUIRED`) | el dueño |
| Qué hacer si el pago se revierte después | BLOQUEADO (`DECISION_REQUIRED`) | el dueño |

## Por qué un expediente no se cierra al pagar tarde
`garantia` no escucha el pago de una cuota: no hay consumidor de `aportes.aporte_cobrado`, y `SUBSANADO` solo nace de un
descargo o una apelación aceptados. Sin cobertura del fondo no hay fila de deuda, así que el expediente sigue abierto y
cuenta como deuda (su monto involucrado). Con `MODELO_A_HABILITADO=false` (el valor por omisión) no corre la cobertura
automática ni la reposición: ahí el levantamiento solo no se dispara.

Propuesta (sin aplicar): al confirmarse el pago que deja la cuota en cero, y sin cobertura, pasar el expediente a
`SUBSANADO` con su motivo. No borra el atraso (supuesto A1 de `ResolucionDelAtraso`), pero cambia sanciones y
reputación: lo decide el dueño.

## Evidencia
Salidas citadas arriba; no se guardaron archivos aparte.

## No cubierto
- TEST y cualquier servidor. El flujo con Kafka de punta a punta (se prueba el caso de uso que llama el consumidor).
- Suite de integración completa de `garantia` en la Mac: las pruebas con Testcontainers no corren sin Docker; las corre la CI.

## Desvíos del plan
- No se agregó un consumidor nuevo: uno aparte competiría con el que abona y podría leer antes que el abono. El
  levantamiento va dentro del consumidor de reposiciones y sobrantes, y de la imputación de un pago.
- Hubo que ampliar `ck_lista_retiro_motivado` (desde `docs/Restricciones.md`) para admitir el motivo `CU-27:` sin persona.

## Riesgos residuales
- El esquema va **antes** que el servicio: con la restricción vieja, el abono que levantaría falla entero y se reintenta.
- La compensación al cierre del ciclo y el castigo no levantan: no son un pago de la persona.

## Decisiones y ambigüedades
- `pagarLaLevanta` se interpreta como «restricción de cobranza». A confirmar con el dueño.
- Otro expediente con su deuda ya saldada no bloquea, aunque su estado siga abierto (nada lo cierra hoy).
