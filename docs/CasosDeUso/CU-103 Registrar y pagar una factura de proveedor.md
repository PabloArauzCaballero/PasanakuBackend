---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-103
criticidad: alta
actores: [Contabilidad, Tesorería]
normas: [Ley 393 (libros y conservación), Código de Comercio, SIN]
---

# CU-103 — Registrar y pagar una factura de proveedor

> **Objetivo.** Que la empresa le pague a un proveedor externo con la misma
> disciplina de partida doble y segregación de funciones que cualquier otro
> movimiento de dinero del sistema.

## Actores y disparador

- **Actor principal:** Contabilidad (registra y aprueba), Tesorería (paga).
- **Disparadores:** llega una factura física o electrónica de un
  [[tercero_comercial]], vinculada o no a una [[orden_compra]] previa.

## Precondiciones

1. Existe el [[tercero_comercial]] emisor.
2. Si hay [[orden_compra]] asociada, está en estado `APROBADA` o
   `RECIBIDA_PARCIAL`/`RECIBIDA_TOTAL`.
3. El [[periodo_contable]] de la fecha de emisión está `ABIERTO` o, si ya cerró, hay otro
   abierto después. La factura conserva su fecha original y cuenta en ese mes abierto; el
   cerrado no se reabre ni cambia. **Criterio provisional**, a confirmar con Contabilidad.

## Flujo principal

1. Se registra la [[factura_proveedor]] con `numero_factura`, `monto`, `moneda`,
   `fecha_vencimiento` y estado `REGISTRADA`.
   El centro de costo y la cuenta de gasto son opcionales y se eligen de una lista
   (`consultarOpcionesDeGasto`): los centros son del ERP y las cuentas las da el libro
   (`listarCuentasDeGasto`). Si la orden ya trae centro, vale ese. Sin cuenta elegida, el
   libro usa la cuenta general de gastos; si el libro no contesta, la factura se carga igual.
   El IVA que dice la factura también es opcional: se guarda como viene (`iva_declarado`). El sistema
   no lo calcula ni lo compara con una tasa.
2. **Otra persona** la aprueba (`aprobarFacturaDeProveedor`): queda una fila en
   [[aprobacion_factura_proveedor]]. No puede ser quien la cargó, quien pidió su orden
   ni quien dio de alta al proveedor (`R-CTB-15`). El aprobador es el sujeto autenticado
   (el token), nunca un dato del cuerpo. Si no consta quién la cargó, pidió la orden o dio
   de alta al proveedor, no se aprueba ni se paga hasta que alguien lo reconfirme
   (`AP-CU103-11`, ver [[CU-102 Dar de alta un tercero comercial y su orden de compra]]).
   Si el mes de la emisión ya cerró, se aprueba igual: el hecho cita la fecha original y el
   libro lo asienta en el primer mes abierto, sin tocar lo sellado. Si no hay ninguno
   abierto, `AP-CU103-12`.
   Si su importe llega al tope ([[CU-211 Fijar el tope de la segunda aprobación]]), queda esperando a **otra persona
   más** (`aprobarOtraVezFacturaDeProveedor`, [[segunda_aprobacion_factura]]), que no la cargó, pidió ni aprobó, ni dio
   de alta al proveedor (`R-CTB-55`). Hasta entonces sigue `REGISTRADA`: no se paga ni va al libro.
3. **En la misma transacción** que la aprobación —la segunda, si hace falta— se informa el hecho contable
   (`erp.hecho_contable`: qué pasó, importes y moneda, sin cuentas). El
   [[asiento_contable]] lo escribe `nucleo-financiero` y vuelve enlazado en
   [[enlace_asiento_documento]] (ver
   [[CU-24 Registrar el asiento contable de una operación]] y ADR-096). Mientras
   tanto, la factura vale y se ve sin asiento.
4. Tesorería registra el [[pago_a_proveedor]], con `autorizado_por` **distinto**
   de quien aprobó la factura (`R-SEG-04`). `autorizado_por` es el sujeto autenticado
   (el token), nunca un dato del cuerpo de la petición. La forma de pago es
   `TRANSFERENCIA` o `CHEQUE`, con el número de su comprobante, que no se repite
   (`R-CTB-16`). No se paga en efectivo ni por QR. Tampoco paga quien cargó la factura o
   dio de alta al proveedor.
   El pago lleva su `Idempotency-Key` (obligatoria): `R-CTB-11`.
5. Lo pagado y el saldo se derivan de los pagos. **En la misma transacción** se
   informa el hecho contable del pago, y si `saldo_pendiente = 0`, `estado = 'PAGADA'`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1c | El proveedor ya tiene ese número de factura, escrito con otros espacios, signos o mayúsculas | Se rechaza (`R-CTB-04`): cargarla dos veces es pagarla dos veces. La serie cuenta: «1-12» y «11-2» son dos facturas |
| 2a | Las facturas de un proveedor en siete días corridos llegan juntas al tope, y ninguna sola | Se avisa a quien aprueba y la que se aprueba exige la segunda aprobación (`R-CTB-55`) |
| 2c | Quien dio la segunda aprobación la repite, por un corte de red | Recibe la factura como está; no se informa otra vez |
| 2b | El mes cierra con compras que esperan la segunda firma | El cierre las muestra y no se frena; al firmarlas, su gasto se asienta en el mes abierto |
| 4a | `autorizado_por` del pago es la misma persona que `aprobada_por` de la factura | El sistema rechaza el pago (`R-SEG-04`) |
| 1a | El período contable de la fecha de emisión está `CERRADO` | Se rechaza el registro; la factura se asienta en el período abierto vigente con nota |
| 1b | La factura cita una orden y, con las anteriores, supera lo aprobado | Se rechaza y dice cuánto queda por facturar (`R-CTB-13`) |
| 4d | El pago llega en otra moneda que la factura | Se rechaza (`R-CTB-12`): no hay conversión en un pago a proveedor |
| — | Pago parcial de una factura | La factura queda `PAGADA_PARCIAL`; admite más de un `pago_a_proveedor` |
| 4b | El mismo pago se repite con la misma `Idempotency-Key` (red, cliente o cola reintentan) | Responde lo mismo que el original, sin registrar otro pago ni otro evento (`R-CTB-11`) |
| 4c | La misma `Idempotency-Key` llega con otro monto, otra forma de pago u otro autorizante | Se rechaza (`CLAVE_DE_IDEMPOTENCIA_REUTILIZADA`): responder con el pago viejo haría creer que el nuevo se hizo |
| — | Se necesita anular una factura ya aprobada sin pagos | `estado = 'ANULADA'` con motivo; **no se borra** (`R-AUD-01`) |

## Postcondiciones

- Toda factura de proveedor aprobada tiene su asiento contable, y todo pago tiene
  el suyo: el saldo de cuentas por pagar del mayor coincide con la suma de
  `saldo_pendiente` de las facturas no anuladas.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU103 = z.object({
  terceroComercialId: z.string().uuid(),
  ordenCompraId: z.string().uuid().optional(),
  numeroFactura: z.string().max(30),
  fechaEmision: z.string().date(),
  fechaVencimiento: z.string().date(),
  monto: MontoSchema,
  aprobar: z.literal(false).optional(), // en desuso: aprueba otra persona, en otra operación
}).strict()

export const EntradaPagoCU103 = z.object({
  monto: MontoSchema,
  moneda: z.enum(['BOB', 'USD']),
  formaPago: z.enum(['TRANSFERENCIA', 'CHEQUE']),
  numeroComprobante: z.string().max(40),
  corrigeAlAnulado: z.boolean().optional(), // vuelve a cargar el que se anuló por un dato equivocado (CU-210)
}).strict() // + cabecera Idempotency-Key (UUID) obligatoria; `autorizadoPor` es el token

export const SalidaCU103 = z.object({
  facturaProveedorId: z.string().uuid(),
  estado: z.string(),
  asientoContableId: z.string().uuid(),
}).strict()

export const ErroresCU103 = {
  PERIODO_CERRADO: 'AP-CU103-01',
  MISMO_APROBADOR_Y_PAGADOR: 'AP-CU103-02',
  FACTURA_DUPLICADA: 'AP-CU103-03',
  MONTO_PAGO_MAYOR_AL_SALDO: 'AP-CU103-04',
  CLAVE_DE_IDEMPOTENCIA_REUTILIZADA: 'AP-CU103-05',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU103-06',
  MONEDA_DISTINTA: 'AP-CU103-07',
  APROBACION_NO_ADMITIDA: 'AP-CU103-08',
  COMPROBANTE_NO_ADMITIDO: 'AP-CU103-09',
  IMPORTE_NO_ADMITIDO: 'AP-CU103-10',
  SIN_AUTOR_CONOCIDO: 'AP-CU103-11',
  SIN_PERIODO_DONDE_ASENTAR: 'AP-CU103-12',
  IVA_NO_ADMITIDO: 'AP-CU103-13',
  FALTA_SEGUNDA_APROBACION: 'AP-CU103-14',
  YA_INTERVINO: 'AP-CU103-15',
  PAGO_POR_VOLVER_A_CARGAR: 'AP-CU103-16',
  PROVEEDOR_EN_ESPERA: 'AP-CU103-17',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `PERIODO_CERRADO` | Retirado: ya no se devuelve. La factura de un mes cerrado se carga en el mes abierto |
| `MISMO_APROBADOR_Y_PAGADOR` | `pago_a_proveedor.autorizado_por` = `factura_proveedor.aprobada_por` |
| `FACTURA_DUPLICADA` | Ya existe una factura con el mismo `numero_factura` para ese tercero (`UQ`) |
| `MONTO_PAGO_MAYOR_AL_SALDO` | El pago excede `saldo_pendiente`, o la factura excede lo que queda por facturar de su orden (`R-CTB-13`) |
| `CLAVE_DE_IDEMPOTENCIA_REUTILIZADA` | La `Idempotency-Key` ya registró otro pago de esa factura (otro monto, forma o autorizante) |
| `FILTRO_DE_LISTADO_INVALIDO` | En el listado del backoffice: cursor a medias (`antesDe` sin `antesDeId` o al revés) o un estado fuera del catálogo |
| `MONEDA_DISTINTA` | El pago no va en la moneda de la factura, o la factura no va en la de su orden (`R-CTB-12`) |
| `APROBACION_NO_ADMITIDA` | Aprueba quien la cargó, pidió la orden o dio de alta al proveedor; ya no espera aprobación; o es anterior a guardar quién la cargó (`R-CTB-15`) |
| `COMPROBANTE_NO_ADMITIDO` | Falta el número, ya respalda otro pago, o el pago es en efectivo (`R-CTB-16`) |
| `IMPORTE_NO_ADMITIDO` | La factura no es en bolivianos al cargarla, o su importe o el del pago no es positivo con hasta dos decimales. Al pagar no se mira la moneda del alta: una factura de antes se paga en la suya |
| `SIN_AUTOR_CONOCIDO` | No consta quién cargó la factura, pidió su orden o dio de alta al proveedor |
| `SIN_PERIODO_DONDE_ASENTAR` | El mes de la factura cerró y no hay otro abierto después |
| `IVA_NO_ADMITIDO` | El IVA declarado no es menor que el total de la factura, o lleva más de dos decimales |
| `FALTA_SEGUNDA_APROBACION` | Se quiere pagar una factura que llega al tope y espera otra firma |
| `YA_INTERVINO` | Da la segunda aprobación quien cargó, pidió o aprobó la compra, o dio de alta al proveedor |
| `PAGO_POR_VOLVER_A_CARGAR` | La factura tiene un pago por volver a cargar y este no dice que lo corrige, o lo dice y no hay ninguno (`R-CTB-57`) |
| `PROVEEDOR_EN_ESPERA` | La cuenta del proveedor cambió y todavía no pasó la espera (`R-CTB-60`) |

**Listado del backoffice (carril A).** `GET /erp/facturas-de-proveedor` (`listarFacturasDeProveedor`) es la cola de cuentas por pagar, de la emisión más reciente a la más antigua (cursor `(fechaEmision, id)`). Lo pagado, el saldo y el estado se **derivan de `pago_a_proveedor`**, igual que al pagar: la factura es append-only y sus columnas `monto_pagado` y `estado` se quedan como nacieron. `aprobadaPorLaSesion` la resuelve el servidor contra el sujeto del token (R-CTB-05): el cliente no compara identidades. Tesorería la lee con `CONTABILIDAD_ERP_PAGAR` porque paga desde ella. Exige `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR`, `CONTABILIDAD_ERP_PAGAR` o `CONTABILIDAD_ERP_REPORTES`. Pagina por cursor keyset con desempate por id (`limite` 1..100, 25 por omisión); un filtro inválido es `AP-CU103-06` y no una lista vacía.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `validarSegregacionAprobacionPago` | Compara aprobador y pagador; puro |
| Molécula | `FacturaProveedorRepositorio` | Alta, aprobación y actualización de saldo |
| Molécula | `PagoAProveedorRepositorio` | Alta append-only de pagos |
| Organismo | `CU103RegistrarFacturaYPago` | Abre transacción, genera asientos vía `CU24RegistrarAsiento` |
| Página | `apps/backoffice` — cuentas por pagar | Listado con vencimiento visible, acción de pago con doble confirmación |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `factura_proveedor.aprobada` | Genera el asiento de la obligación | `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR` |
| `pago_a_proveedor.registrado` | Genera el asiento del egreso y actualiza saldo | `CONTABILIDAD_ERP_PAGAR` |
| — (listado `listarFacturasDeProveedor`) | — | `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR`, `CONTABILIDAD_ERP_PAGAR` o `CONTABILIDAD_ERP_REPORTES` |

## Interfaz

- **App:** No tiene pantalla: es gestión administrativa interna.
- **Backoffice:** La factura se carga desde su orden aprobada, con lo que le queda por facturar a la vista. Cuentas
  por pagar con vencimiento destacado, acción de aprobar
  y de pagar separadas por permiso.

  Si el ambiente todavía no registra pagos, el listado trae `pagoHabilitado: false`: la pantalla lo dice y no ofrece la acción.
  Lo decide `aportaya.erp.dinero.habilitado`, que se enciende junto con las rutas del borde.

## Restricciones aplicables

`R-AUD-01` · `R-AUD-05` · `R-AUD-06` · `R-CTB-01` · `R-CTB-04` · `R-CTB-05` · `R-CTB-11` · `R-CTB-12` · `R-CTB-13` · `R-CTB-55` ·
`R-CTB-15` · `R-CTB-16` · `R-CTB-51` · `R-CTB-57` · `R-CTB-60`

## Evidencia que deja

[[aprobacion_factura_proveedor]] · [[enlace_asiento_documento]] · [[tercero_comercial]] · [[orden_compra]] · [[factura_proveedor]] ·
[[pago_a_proveedor]] · [[asiento_contable]]

## Criterios de aceptación

```gherkin
Dada una cuenta confirmada que todavía espera
Cuando Tesorería paga al proveedor
Entonces el sistema devuelve PROVEEDOR_EN_ESPERA y no queda pago; cumplida la espera, se paga

Dado un pago transferido a la cuenta de antes y vuelto a cargar tras cambiarla
Cuando se guarda
Entonces dice la cuenta a la que salió la plata, no la vigente hoy; un cheque no dice ninguna

Dada una cuenta vigente
Cuando quiere pagar quien la propuso o quien la confirmó
Entonces el sistema devuelve MISMO_APROBADOR_Y_PAGADOR; otra persona paga

Dada una factura de antes en dólares
Cuando Tesorería la paga en dólares
Entonces se registra el pago aunque hoy se cargue solo en bolivianos

Dada una compra que llega al tope
Cuando la aprueba una sola persona
Entonces no se paga ni va al libro hasta que la aprueba otra que no intervino

Dada una compra que espera la segunda firma
Cuando cierra su mes
Entonces el cierre lo muestra, no se frena, y al firmarla su gasto se informa con su fecha original

Dadas dos compras del mismo proveedor en siete días que juntas llegan al tope
Cuando van a aprobarse
Entonces cada una lo avisa y pide la segunda aprobación

Dadas dos compras del mismo proveedor cargadas la misma semana con fechas de emisión alejadas
Cuando se aprueba la segunda
Entonces pide la segunda aprobación

Dado el tope que la base trae cargado
Cuando se aprueba una compra de 9.999,99 y otra de 10.000,00
Entonces la primera queda aprobada y la segunda espera a Dirección

Dado el tope que la base trae cargado y ya confirmado otro por dos personas
Cuando se vuelve a sembrar la base
Entonces sigue rigiendo el que confirmaron

Dada una factura_proveedor aprobada con saldo_pendiente > 0
Cuando Tesorería registra un pago_a_proveedor por el saldo total
Entonces la factura pasa a estado PAGADA y queda su asiento contable enlazado

Dada una factura aprobada por la usuaria Ana
Cuando Ana intenta autorizar también el pago de esa misma factura
Entonces el sistema devuelve MISMO_APROBADOR_Y_PAGADOR

Dado un período contable cerrado
Cuando se registra una factura con fecha de emisión dentro de ese período
Entonces queda cargada con su fecha original, cuenta en el primer mes abierto y el período cerrado no cambia

Dada una factura en BOB
Cuando se aprueba
Entonces informa un solo hecho contable, con su total, su moneda y sin cuentas

Dada una factura cargada por Ana
Cuando Ana intenta aprobarla
Entonces el sistema devuelve APROBACION_NO_ADMITIDA y la factura sigue sin aprobar

Dado una factura aprobada
Cuando se paga cero
Entonces se rechaza y no queda pago

Dado un pago parcial ya registrado con una clave de idempotencia
Cuando se repite el mismo pago con la misma clave
Entonces el sistema responde lo mismo que la primera vez y no registra otro pago

# Listado del backoffice (backoffice carril A)
Dada una factura aprobada y pagada en parte
Cuando Tesoreria lista las cuentas por pagar
Entonces la ve PAGADA_PARCIAL con lo pagado y el saldo derivados de sus pagos, y no aprobada por ella

Dada una factura aprobada por quien consulta
Cuando lista las cuentas por pagar
Entonces la fila dice que la aprobo la sesion, para que no se le ofrezca pagarla

Dadas dos facturas del mismo dia y una de ellas pagada entera
Cuando Tesoreria las recorre de a una o filtra por PAGADA
Entonces no se repiten y la pagada figura PAGADA con saldo cero

Dado quien solo da la segunda firma de las compras grandes
Cuando quien solo firma mira las facturas, sus pagos o su archivo
Entonces ve las que piden segunda firma, antes y después de darla, y ninguna otra
```

## Ver también

[[CU-101 Presupuestar por centro de costo]] · [[CU-102 Dar de alta un tercero comercial y su orden de compra]] · [[CU-24 Registrar el asiento contable de una operación]] · [[CU-210 Anular un documento de compra o de cobro]] · [[CU-211 Fijar el tope de la segunda aprobación]] · [[CU-212 Guardar el archivo de una factura]]

## Rendición de gastos

Quien pagó un gasto por la empresa lo rinde y otra persona aprueba o rechaza, una sola vez (`R-CTB-63`). Aprobar no paga ni asienta.

Un mismo comprobante (emisor, número y fecha) no se rinde dos veces, salvo que la rendición anterior se haya rechazado
(`R-CTB-65`).
