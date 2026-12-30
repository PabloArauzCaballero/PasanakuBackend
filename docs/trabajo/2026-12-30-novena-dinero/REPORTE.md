> **AVANCE: 0 / 7 — 0 %.** Decisiones 3, 6, 7 y 5 escritas; 1, 4 y 2 sin empezar. Pruebas en cola.

# Reporte — Novena tanda, lote «dinero»

- Fecha: 2026-12-30 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/f1-novena-dinero-20261230`
- Peldaño: `WRITTEN`.

## Completado
ninguna

## A medias
| Decisión | Qué está escrito | Qué falta |
|---|---|---|
| 3 · aprueba Contabilidad | Permiso `RESTITUCION_AUTORIZAR` (solo CONTABILIDAD), rutas, contrato 4.4.0, portal | Resultado de pruebas; clientes y ejemplos con `scripts/regenerar.sh` completo |
| 6 · suspendida sin recargo | `aportes.acceso_para_recargo` (R-GRP-26), consumidor de `identidad.cuenta_restringida`, pacto | Resultado de pruebas; consumidor Kafka solo en CI |
| 7 · mora anulada | Un caso anulado a mano (dos personas) lo reemplaza una persona, no el sistema | Resultado de pruebas |
| 5 · recargos sobrantes | Reparto al devolver el fondo, **apagado** (`REPARTO_DE_RECARGOS_HABILITADO`), columna `monto_por_recargos` | Resultado de pruebas; segunda firma |

## Pendiente
| Decisión | Estado | Qué lo destraba |
|---|---|---|
| 1 · cobra quien esperaba | TODO | Cuentas `CUENTA_LOGICA_RESTITUCION_*` (Contabilidad) y el paso que paga a quien esperaba, que no existe |
| 4 · aviso y reclamo antes de cobrar | TODO | Nadie consume `restitucion_requerida`: hoy no hay aviso. Falta el plazo para reclamar |
| 2 · dar por perdida con dos áreas | TODO | Sigue apagado. Hoy autoriza solo `RESTITUCION_AUTORIZAR`; falta exigir además Dirección |

## Evidencia
Ver `evidencia/`.

## No cubierto
- Navegador, app, Kafka, CI.
- Decisión 5: fondos ya cerrados con recargos dentro no se vuelven a repartir. Los recargos que fueron a la billetera del grupo (el fondo no alcanzó) son de quien esperaba y no se tocan.

## Desvíos del plan
`PLAN.md` se escribió después de empezar el código de las decisiones 3, 6 y 7.

## Riesgos residuales
- D3: si hay una sola persona en Contabilidad y ella pidió o autorizó el reverso, nadie aprueba (R-BIL-62).
- D3: no se agregó incompatibilidad entre `TESORERIA_OPERAR` y `RESTITUCION_AUTORIZAR`.
- D6: un aviso de suspensión que llega tarde puede encontrar el recargo ya generado.
- D5: la devolución del fondo la dispara una sola persona o el grupo perfecto; el interruptor queda apagado.
- D5: no hay código que anote aportes en el fondo (`APORTE_PERIODICO`/`CONSTITUCION` solo se leen), así que por eso se reparte según lo aportado al grupo (`aportes`).

## Decisiones y ambigüedades
| Pregunta para el dueño | Recomendación |
|---|---|
| «Lo que aportó cada uno»: ¿cuotas pagadas al grupo o aportes al fondo? Se tomó cuotas al grupo | Cuotas al grupo |
| ¿Encender el reparto exige una segunda firma al devolver el fondo? | Sí |
| Al reactivar una cuenta, ¿los días no suspendidos generan el recargo sin gracia extra? Hoy sí | Sí |
| ¿Cuántos días tiene para reclamar quien debe por un pago anulado? | Definirlo con Cumplimiento |
| ¿Se prohíbe tener a la vez Tesorería y la autorización de restituciones? | Sí |
