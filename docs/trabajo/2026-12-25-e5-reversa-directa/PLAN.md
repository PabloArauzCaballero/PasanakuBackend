# Plan — La reversa directa no vale para compras entregadas ni pagos con QR (condición 132)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`nucleo-financiero`) · Predecesor: `2026-12-25-e5-beneficiario-no-decide` (#1088)
- Resultado observable: pedir o autorizar a mano la reversa de una compra entregada responde que el caso se registra en Soporte; la de un pago
  con QR responde que todavía no se hace. En los dos casos no se mueve nada.
- Kill-test: dos personas del cargo reversan por la ruta un pago con QR.

## Hallazgos (con ruta)
- Ningún servicio llama a `/billetera/reversos`: solo personas. Reembolsos de cuotas (`ConsumoDeReembolsos`), comisiones
  devueltas (`ConsumoDeComisionDevuelta`) y retenciones liberadas de una compra (CU-13) van por otro camino.
- A un aliado se le paga recién con la entrega confirmada (`CU13PagarAlAliado`): su transacción nace de una retención. El pago con
  QR a un negocio lleva el mismo tipo, sin retención.
- `cumplimiento.reclamo_cliente` no guarda qué compra se reclama. El reclamo de una entrega, con su compra y su resolución, vive
  en `conversaciones.reclamo_entrega`, en la rama `-h3`, que todavía no está en `dev`.

## Alcance
- IN: la compuerta en pedir y autorizar, con su código y mensaje; el interruptor del pago con QR, apagado.
- OUT: la excepción del reclamo a favor, hasta que `-h3` entre; permisos; pantallas.
- Ambigüedades: un pago con QR entre dos personas también cuenta como pago con QR. Confirmado por la orquestadora: cerrado por ahora.

## H1 — La reversa directa se cierra donde corresponde
**CA:** Dado un pago con QR o una compra entregada, cuando alguien pide o autoriza su reversa, entonces se rechaza con su motivo y
el saldo no cambia; y lo demás se sigue reversando.
**DoD:** suite de `nucleo-financiero` en verde con rol real; controles.
**Estado:** HECHO

### H1.S1 — Compuerta
**CA:** los dos casos cerrados en los dos actos.
**DoD:** `CU14ReversaDirectaTest`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Compra entregada | AP-CU14-11 al pedir y al autorizar | `CU14ReversaDirectaTest` → PASS | HECHO |
| H1.S1.M2 | Pago con QR, a negocio y entre personas | AP-CU14-12; con el interruptor, pasa | `CU14ReversaDirectaTest` → PASS | HECHO |
| H1.S1.M3 | Una solicitud pendiente de antes se puede rechazar | 200 y RECHAZADA | `CU14ReversaDirectaTest` → PASS | HECHO |
| H1.S1.M4 | Los otros caminos siguen andando | reembolso, comisión, compra deshecha y reversos comunes | suite completa → PASS | HECHO |
| H1.S1.M5 | La reversa que nace de un reclamo a favor, verificada contra soporte | solo con un reclamo resuelto de esa compra | trabajo propio | DESCARTADO |

M5 se descarta de este trabajo: el reclamo que existe en soporte (CU-162, rama `-h3`) es de una compra que sigue **retenida**, y se
resuelve pagando o liberando. No hay todavía un reclamo de una compra ya pagada al negocio, que es de donde nacería esta reversa.
Hace falta definir ese reclamo antes de abrir la excepción. Mientras tanto la puerta queda cerrada.
