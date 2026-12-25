# Plan — Una operación sin tarifa no sale gratis

- Fecha: 2026-12-25 · Servicios: `tarifas`, `nucleo-financiero` · Predecesor: #1059 (`…-h6`, corrige los nombres) · Origen: condición 98 (producción)
- Resultado observable: si a una operación le falta su tarifa, se rechaza y Operaciones se entera; lo gratuito está escrito en el tarifario.
- Kill-test: quitar un concepto del tarifario y cotizar esa operación da 0 con `gratuita: true`.

## Hallazgos (en el código)
- `tarifas` contesta «esa operación no tiene comisión» cuando no encuentra el concepto (`CU30CotizarComision`), y `nucleo-financiero` lo lee como precio cero (`CotizadorPorHttp.esGratuita`). `aportes` ya lo rechaza.
- `COMPRA_A_ALIADO` (la venta en la tienda, y el QR del local si se le pone tarifa) es gratis solo porque falta su concepto.
- La regla R-TAR-02 impide cambiar un concepto vigente, no agregar uno: la semilla se puede volver a correr sobre una base que ya existe.
- **Ajeno:** el simulador público de costos (`apps/web/.../simulador-de-costos.ts`) pregunta por hechos que no existen (`ENTREGA_FONDO`, `ORDEN_RECARGA`, `ORDEN_RETIRO`). Hoy contesta «no tiene comisión», también para cobrar el turno, que sí cobra. Se avisa.

## Alcance
- IN: la respuesta de `tarifas`, cómo la lee `nucleo-financiero`, el concepto gratuito de la compra, el control de CI.
- OUT: `apps/web`; ponerle precio a algo; `aportes`, que ya rechaza.
- Ambigüedades: ninguna. Que la venta en la tienda sea gratuita es lo que pasa hoy (decisión de Pablo citada en `CU13PagarAlAliado`).

## H1 — Lo gratuito se escribe, y lo que falta se rechaza
**CA:** Dada una operación sin tarifa, cuando se cotiza, entonces se rechaza con un motivo claro y no se mueve plata. **DoD:** pruebas con la base real y regresión. **Estado:** EN CURSO

### H1.S1 — Los cambios
**CA:** nada de lo que hoy es gratis deja de funcionar. **DoD:** las de abajo. **Estado:** EN CURSO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Sembrar `COM_COMPRA` gratuito para `COMPRA_A_ALIADO` | La segunda siembra no inserta nada | `sembrar.sql` dos veces | TODO |
| H1.S1.M2 | `tarifas` no dice «gratuita» cuando falta el concepto | 422 AP-CU30-01, sin `gratuita`, y no guarda nada | `*CU30*` | TODO |
| H1.S1.M3 | `nucleo-financiero` no lee ese rechazo como cero | Cotizar, cargar, retirar y pagarle al negocio se rechazan sin mover plata; queda en el registro qué hecho falta | `*Cotizador*`, `*PactoTarifas*` | TODO |
| H1.S1.M4 | Control de CI: cada hecho que un servicio cotiza tiene su concepto sembrado | Falla si falta; con `--self-test` | `python3 scripts/verificar_tarifas.py` | TODO |
| H1.S1.M5 | Regresión de los dos servicios | 0 fallas | los cinco corredores | TODO |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Se despliega `nucleo-financiero` antes que la semilla | Las ventas de la tienda quedan esperando su pago, con el saldo retenido | Orden: semilla, `tarifas`, `nucleo-financiero`. Se retoman solas al sembrar |
