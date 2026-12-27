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
- **Actor secundario:** el usuario que representa al socio comercial dueño de la publicación ([[representante_socio_comercial]] `ACTIVO`; confirma la entrega).
- **Sistema:** el trabajo programado de núcleo que vence retenciones y el consumidor de
  `nucleo_financiero.retencion_liberada` en publicidad.

## Precondiciones

1. La [[publicacion_comercial]] está a la venta (CU-138) y su `entrega_estimada_dias` es
   menor que los 7 días de la retención (ambigüedad A-H5-1, opción (a) del diseño).
2. El participante tiene saldo disponible en su billetera `USUARIO` (núcleo lo verifica).

## Flujo principal

1. El participante confirma la compra con `Idempotency-Key`, el precio que vio, su billetera, si
   quiere la [[sucursal_socio]] donde va a retirar, y su confirmación con segundo factor (`evidenciaMfa`).
2. Publicidad registra la [[compra_a_aliado]] `PENDIENTE_RETENCION` y reserva una unidad
   de stock (`stock_reservado + 1` con la precondición en el `UPDATE`).
3. Publicidad pide a núcleo `retenerSaldo` (motivo `COMPRA_A_ALIADO`, referencia la compra,
   vence en 7 días) con una clave derivada de la de la compra, y le pasa la confirmación con la clave de la
   persona. Núcleo la verifica y la consume; publicidad no la guarda ni la registra. La compra pasa a `RETENIDA`.
4. El aliado confirma la entrega con el código de quien compró
   ([[CU-167 Entregar una compra con un código de un solo uso]]): publicidad marca la compra `ENTREGA_CONFIRMADA`, pone
   `ejecucion_pendiente` en la retención y pide `pagarAlAliado`; núcleo ejecuta la
   retención y asienta en la misma transacción; la compra pasa a `PAGADA`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Misma `Idempotency-Key` repetida | La misma compra, sin segunda retención |
| 1b | El precio cambió | 422 `PRECIO_CAMBIO`, nada se reserva |
| 1c | La sucursal no está activa o es de otro negocio | 422 `SUCURSAL_NO_DISPONIBLE`, nada se reserva |
| 2a | Sin stock | 422 `SIN_STOCK` |
| 3a | Saldo insuficiente | 422 `SALDO_INSUFICIENTE`; la compra queda `RECHAZADA` y el stock vuelve |
| 3c | Falta la confirmación, o venció, ya se usó o es de otra compra o importe | 422 `AP-CU13-12` o `AP-CU13-13`, de núcleo; `RECHAZADA`, sin saldo apartado y con el stock devuelto. Con `AP-CU13-12` se confirma y se repite con la **misma** clave; con `AP-CU13-13`, otra clave y otra confirmación |
| 3f | Repite la compra ya hecha con la misma clave y otra confirmación (cerró la app sin ver la respuesta) | La compra original, sin gastar otra confirmación. Si cambia producto, importe, sucursal o persona, se rechaza |
| 3g | Publicidad muere a mitad de la compra y se repite con la misma clave | 409 `AP-CU00-02` («se está terminando») hasta un minuto; después la retoma, sin apartar el saldo dos veces |
| 3d | Se repite la clave de una compra `RECHAZADA` | El mismo 422 que la primera vez, salvo que solo le faltara la confirmación y ahora la traiga (3c) |
| 3e | Nunca se supo si el saldo se apartó | Un día después de cuando se habría liberado solo, el trabajo la cierra `RECHAZADA` y el stock vuelve |
| 3b | Núcleo no responde | 503; la compra queda `PENDIENTE_RETENCION` y el reintento con la misma clave la retoma |
| 4a | Confirma otro aliado u otra persona | 404, sin contar por qué (BOLA) |
| 4b | La retención venció antes de ejecutarse | 422 `COMPRA_VENCIDA`; la plata ya volvió a la persona |
| 4c | Núcleo caído al pagar | la compra queda `ENTREGA_CONFIRMADA`; el trabajo programado la termina, y repetir también |
| 4d | Núcleo rechaza el pago por una regla | `PAGO_FALLIDO`: no se reintenta solo y se avisa como error; la retención sigue. Si la falla es pasajera (tarifas no contesta, servicio sin permiso), la compra sigue `ENTREGA_CONFIRMADA` y se reintenta |
| 5a | Cancela mientras el negocio confirma | Gana quien bloqueó la compra primero: con la cancelación pedida ya no se entrega, y con la entrega confirmada ya no se cancela |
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

```ts
export const EntradaCU139 = z.object({
  publicacionId: z.string().uuid(),
  cuentaBilleteraId: z.string().uuid(),
  montoEsperado: z.object({ monto: z.string().regex(/^\d+\.\d{2}$/), moneda: z.literal('BOB') }),
  sucursalId: z.string().uuid().nullable().optional(),
  evidenciaMfa: z.string().max(4096).nullable().optional(), // sin ella decide núcleo: AP-CU13-12 si la exige
}).strict()

export const ErroresCU139 = {
  PRECIO_CAMBIO: 'AP-CU139-01',
  PUBLICACION_NO_VIGENTE: 'AP-CU139-02',
  SIN_STOCK: 'AP-CU139-03',
  SALDO_INSUFICIENTE: 'AP-CU139-04',
  PLAZO_DE_ENTREGA_FUERA_DE_RETENCION: 'AP-CU139-05',
  COMPRA_YA_CERRADA: 'AP-CU139-06',
  COMPRA_VENCIDA: 'AP-CU139-07',
  CLAVE_DE_OTRA_OPERACION: 'AP-CU139-08',
  BILLETERA_NO_DISPONIBLE: 'AP-CU139-09',
  BILLETERA_RECHAZADA: 'AP-CU139-10',
  SUCURSAL_NO_DISPONIBLE: 'AP-CU139-11',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PRECIO_CAMBIO` | El precio que vio la persona no es el vigente: no se reserva nada |
| `PUBLICACION_NO_VIGENTE` | La oferta no está a la venta (no existe, venció, se retiró) |
| `SIN_STOCK` | No queda stock para reservar |
| `SALDO_INSUFICIENTE` | Núcleo no pudo retener: no hay disponible |
| `PLAZO_DE_ENTREGA_FUERA_DE_RETENCION` | La entrega estimada no entra en los 7 días de la retención (A-H5-1) |
| `COMPRA_YA_CERRADA` | La compra ya no está en el estado que la operación exige |
| `COMPRA_VENCIDA` | La retención se liberó por vencimiento antes de pagarse: la plata volvió a la persona |
| `CLAVE_DE_OTRA_OPERACION` | La clave ya identifica otra compra u otra operación |
| `BILLETERA_NO_DISPONIBLE` | Núcleo no respondió (503): reintentar con la misma clave retoma |
| `BILLETERA_RECHAZADA` | Núcleo rechazó la retención o el pago por otra regla (billetera ajena o no personal, cuenta de sistema ausente) |
| `SUCURSAL_NO_DISPONIBLE` | La sucursal elegida no está activa o no es del negocio que vende |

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
- **Portal del socio:** «Confirmar entrega» en Ventas, con el código (CU-167).

## Restricciones aplicables

`R-PUB-08` (idempotencia, stock y precondición en la escritura) · `R-PUB-17` (la sucursal es de ese negocio) ·
`R-PUB-21` (sin código usado no hay entrega confirmada). Del lado de núcleo valen las de [[CU-13 Retener y liberar saldo]]: un pago por retención, una obligación con aliados por moneda y la retención que nombra la compra.

## Evidencia que deja

[[compra_a_aliado]] · [[compra_a_aliado_operacion]] · [[representante_socio_comercial]] · [[retencion_saldo]] ·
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

Dada una compra sin la confirmación con segundo factor
Cuando llega a núcleo, que es quien sabe si la exige
Entonces publicidad pasa su respuesta

Dada una compra ya pagada al negocio
Cuando su pago se reversa
Entonces el negocio y quien compró la ven revertida, y el stock no vuelve

Dada una sucursal inactiva o de otro negocio
Cuando alguien compra para retirar ahí
Entonces recibe AP-CU139-11 y no se reserva stock ni saldo
```

## Ver también

[[CU-138 Consultar el catálogo de aliados]] · [[CU-13 Retener y liberar saldo]] · [[CU-141 Calificar y reseñar una compra]] ·
[[CU-167 Entregar una compra con un código de un solo uso]] · [[CU-168 Administrar las sucursales del socio]] ·
[[CU-176 Reclamar una compra entregada sin confirmar]]
