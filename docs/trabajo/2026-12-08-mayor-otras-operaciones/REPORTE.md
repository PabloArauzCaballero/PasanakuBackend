# Reporte — Mayor: operaciones de dinero que no generan asiento

> **AVANCE: 1 / 5 — 20,0 %.** Inventario hecho; las 4 brechas halladas esperan una decisión contable (no hay nada en rojo).

- Fecha: 2026-12-08 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/impl2-mayor-integridad-20261208`
- Peldaño de evidencia alcanzado: `DISCOVERED` (inventario por lectura de código; ningún código nuevo).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Inventario de 11 operaciones con ruta y veredicto | `ls evidencia/inventario.md` | PASS — `evidencia/inventario.md` (lectura de código: peldaño `DISCOVERED`) |

## A medias
Ninguna.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S2.M1 | BLOQUEADO (`DECISION_REQUIRED`) | Contabilidad/Pablo: ¿cuentas `1.2.01`/`4.1`/`2.2.01`(`2.2.02`)? ¿el evento lleva el código de cuenta de ingreso (98.1)? |
| H1.S2.M2 | BLOQUEADO (`DECISION_REQUIRED`) | Pablo: ¿el reembolso vuelve a la billetera o sale al banco? |
| H1.S2.M3 | BLOQUEADO (`DECISION_REQUIRED`) | Pablo: ningún caso de uso crea `deduccion_entrega`; ¿qué se deduce y a qué cuenta (A6)? |
| H1.S2.M4 | BLOQUEADO (`DECISION_REQUIRED`) | Pablo/contabilidad: ¿el mayor debe ver el fondo de garantía (P-04 retiró los consumidores)? |

## Evidencia
- `evidencia/inventario.md`.

## No cubierto
Todo lo que no es inventario. Retención: queda por leer a qué cuenta va `retencion_ejecutada` (fila 4 del inventario). Sin Docker en la sesión: no hubo integración real, y por eso tampoco se escribió código sin poder probarlo (un consumidor nuevo sin mapeo de cuentas configurado rechazaría eventos en bucle).

## Desvíos del plan
Ninguno. El encargo pedía implementar las que se pudieran: ninguna se pudo sin decisión contable (regla 65, excepción de decisión de negocio).

## Riesgos residuales y deuda
Comisión devengada y reembolso ejecutado salen del sistema sin asiento: el mayor no refleja ingreso por comisión ni devoluciones.

## Decisiones y ambigüedades
Las cuatro preguntas de «Pendiente». Supuesto tomado: ninguno (no se inventó plan de cuentas, regla 97.5.4).
