---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-139
criticidad: alta
actores: [Participante, Socio comercial, Sistema]
normas: [Política comercial interna, Regla 91 (dinero)]
---

# CU-139 — Comprar a un aliado con saldo retenido

> **Objetivo.** Que un participante compre una oferta de la Tienda con el saldo de su
> billetera **personal** sin que la plata salga hasta que el aliado entregue: al comprar,
> el saldo queda **retenido** (CU-13, motivo `COMPRA_A_ALIADO`) 7 días; si el aliado
> confirma la entrega, núcleo ejecuta la retención con **un** asiento a favor de la
> obligación con aliados; si no, la retención se libera sola y la compra se cierra.
> Decisiones de Pablo del 2026-12-04 (CORR-C H5): retención de 7 días; sin comisión por
> ahora, con la comisión leída de `tarifas`; la devolución después de pagar la paga el
> aliado, descontada de su próxima liquidación. El organizador no aparece (RN-18).

## Actores y disparador

- **Actor principal:** el participante con sesión (compra, cancela).
- **Actor secundario:** el usuario del socio comercial dueño de la publicación (confirma la entrega).
- **Sistema:** el trabajo programado de núcleo que vence retenciones y el consumidor de
  `nucleo_financiero.retencion_liberada` en publicidad.

## Precondiciones

1. La [[publicacion_comercial]] está a la venta (CU-138) y su `entrega_estimada_dias` es
   menor que los 7 días de la retención (ambigüedad A-H5-1, opción (a) del diseño).
2. El participante tiene saldo disponible en su billetera `USUARIO` (núcleo lo verifica).

## Flujo principal

1. El participante confirma la compra con `Idempotency-Key`, el precio que vio y su billetera.
2. Publicidad registra la [[compra_a_aliado]] `PENDIENTE_RETENCION` y reserva una unidad
   de stock (`stock_reservado + 1` con la precondición en el `UPDATE`).
3. Publicidad pide a núcleo `retenerSaldo` (motivo `COMPRA_A_ALIADO`, referencia la compra,
   vence en 7 días) con una clave derivada de la de la compra; la compra pasa a `RETENIDA`.
4. El aliado confirma la entrega: publicidad marca la compra `ENTREGA_CONFIRMADA`, pone
   `ejecucion_pendiente` en la retención y pide `pagarAlAliado`; núcleo ejecuta la
   retención y asienta en la misma transacción; la compra pasa a `PAGADA`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Misma `Idempotency-Key` repetida | La misma compra, sin segunda retención |
| 1b | El precio cambió | 422 `PRECIO_CAMBIO`, nada se reserva |
| 2a | Sin stock | 422 `SIN_STOCK` |
| 3a | Saldo insuficiente | 422 `SALDO_INSUFICIENTE`; la compra queda `RECHAZADA` y el stock vuelve |
| 3b | Núcleo no responde | 503; la compra queda `PENDIENTE_RETENCION` y el reintento con la misma clave la retoma |
| 4a | Confirma otro aliado u otra persona | 404, sin contar por qué (BOLA) |
| 4b | La retención venció antes de ejecutarse | 422 `COMPRA_VENCIDA`; la plata ya volvió a la persona |
| 4c | Núcleo caído al pagar | la compra queda `ENTREGA_CONFIRMADA` con la marca puesta; se reintenta con la misma clave |
| 5 | Vence sin entrega o la persona cancela | Núcleo libera y publica `retencion_liberada`; publicidad cierra `LIBERADA` y devuelve el stock una sola vez |

## Postcondiciones

- La plata nunca queda sin dueño: o está en la billetera de la persona (retenida o
  liberada) o en la obligación con aliados (ejecutada).

## Contrato · `openapi/publicidad.yaml` 1.2.0 y `openapi/nucleo-financiero.yaml` 1.9.0

Operaciones (aditivas): `comprarAAliado` (`POST /publicidad/compras`),
`confirmarEntregaDeCompra` (`POST /publicidad/compras/{compraId}/entrega`),
`cancelarCompra` (`POST /publicidad/compras/{compraId}/cancelacion`) — todas con
`Idempotency-Key` obligatoria — y, solo servicio (`SERVICIO_PUBLICIDAD`),
`marcarEjecucionPendiente` y `pagarAlAliado` en núcleo. Importes como cadena decimal con moneda.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Molécula | `CompraAAliadoRepositorio` | Compra, stock y operaciones con la precondición en el `UPDATE` |
| Molécula | `BilleteraPorHttp` | `retenerSaldo`, `marcarEjecucionPendiente`, `pagarAlAliado` con tiempo máximo y circuito |
| Organismo | `CU139ComprarAAliado` | Compra, confirmación, cancelación y liberación |
| Organismo | `CU13PagarAlAliado` (núcleo) | Ejecuta la retención y asienta, solo servicio |
| Página | Detalle de la oferta en `apps/movil` | «Comprar con mi saldo» con hoja de confirmación |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `nucleo_financiero.retencion_liberada`, `nucleo_financiero.pago_a_aliado_asentado` | Vencimiento de retenciones (núcleo) | `PARTICIPANTE` (compra, cancela) · `SOCIO_COMERCIAL` dueño (entrega) · `SERVICIO_PUBLICIDAD` (núcleo) |

## Interfaz

- **App:** detalle de la oferta con «Comprar con mi saldo» y hoja de confirmación
  (precio, plazo de retención, qué pasa si el aliado no entrega); botón bloqueado mientras
  la compra está en curso.
- **Backoffice / aliado:** la confirmación de entrega se expone por API; su pantalla es otro trabajo.

## Restricciones aplicables

`R-PUB-08` (idempotencia, stock y precondición en la escritura) · `R-BIL-24` · `R-BIL-25` · `R-BIL-26`.

## Evidencia que deja

[[compra_a_aliado]] · [[compra_a_aliado_operacion]] · [[retencion_saldo]] ·
[[transaccion_billetera]] · [[movimiento_billetera]].

## Criterios de aceptación

```gherkin
Dado un participante con saldo y una oferta a la venta
Cuando confirma la compra dos veces con la misma clave
Entonces queda una sola compra RETENIDA y una sola retención

Dada una compra RETENIDA
Cuando el aliado dueño confirma la entrega
Entonces núcleo genera un solo asiento cuadrado y la compra queda PAGADA

Dada una compra RETENIDA cuya retención vence mientras el aliado confirma
Cuando corren las dos cosas a la vez
Entonces gana una sola y el stock vuelve como mucho una vez

Dado el evento retencion_liberada de una compra
Cuando llega dos veces
Entonces la compra queda LIBERADA y el stock vuelve una sola vez

Dada una compra de otra persona o de otro aliado
Cuando alguien ajeno intenta confirmarla o cancelarla
Entonces recibe 404 y nada cambia
```

## Ver también

[[CU-138 Consultar el catálogo de aliados]] · [[CU-13 Retener y liberar saldo]]
