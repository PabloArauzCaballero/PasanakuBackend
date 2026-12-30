# Plan — Novena tanda, lote «dinero»

- Fecha: 2026-12-30 · Repos afectados: Pasanaku · Predecesor: `2026-12-28-reversos-octava`
- Resultado observable: las siete decisiones del dueño sobre reversos, recargos y mora llevadas al código, apagadas donde mueven plata.
- Kill-test: Tesorería intenta aprobar un cierre de restitución (debe recibir 403); una cuota de una cuenta suspendida no genera recargo.
- **Desvío declarado:** este archivo se escribió después de empezar el código de las decisiones 3, 6 y 7 (incumple la regla 20).

## Alcance
- IN: núcleo financiero, aportes, garantía, grupos y sus pantallas.
- OUT: tarifas/erp/publicidad, cumplimiento/auditoría, identidad/kyc; encender interruptores; cuentas contables.
- Orden: 3, 6, 7, 5, 1, 4, 2.

## H1 — Las decisiones en el código
**CA:** Dado lo que decidió el dueño, cuando se ejerce cada caso, entonces el sistema hace eso y nada mueve plata sin interruptor.
**DoD:** pruebas dirigidas en verde, verificadores `scripts/verificar_*.py`, formato, `REPORTE.md`.
**Estado:** EN CURSO

### H1.S1 — Decisiones
**CA:** el de H1. **DoD:** el de cada fila. **Estado:** EN CURSO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | D3: aprueba Contabilidad | Tesorería no autoriza; Contabilidad no pide | `:servicios:nucleo-financiero:integrationTest --tests '*CU245*'`, `webTest --tests '*Restituciones*'`, specs del portal | EN CURSO |
| H1.S1.M2 | D6: suspendida sin recargo | Suspendida: vence sin recargo; al volver no cuenta esos días | `:servicios:aportes:integrationTest --tests '*CU21*'` | TODO |
| H1.S1.M3 | D7: mora anulada se reemplaza | Un caso anulado a mano (dos personas) se retoma con uno nuevo y su plazo | `:servicios:garantia:integrationTest --tests '*CU25*'` | TODO |
| H1.S1.M4 | D5: recargos sobrantes (apagado) | Con el interruptor, se reparten según lo aportado y el fondo queda en cero | `:servicios:garantia:integrationTest --tests '*CU29*'` | TODO |
| H1.S1.M5 | D1: cobra quien esperaba a medida que se recupera | Lo recuperado llega a quien esperaba | pruebas CU-245 | TODO |
| H1.S1.M6 | D4: aviso y reclamo antes de cobrar | No se cobra sin aviso ni con reclamo abierto | pruebas CU-245 | TODO |
| H1.S1.M7 | D2: dar por perdida con Dirección y Contabilidad (apagado) | Una sola de las dos no alcanza | pruebas CU-245 | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Turno único de la Mac compartido | Pruebas en cola | Pruebas dirigidas |
