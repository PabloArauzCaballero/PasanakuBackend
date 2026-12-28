---
tags:
  - caso-uso
  - modulo/11-tarifas-comisiones-impuestos-y-facturacion
codigo: CU-33
criticidad: alta
actores: [Soporte, Supervisor]
normas: [SIN, ASFI atención de reclamos]
---

# CU-33 — Devolver comisión y emitir nota de crédito

> **Objetivo.** Reparar un cobro indebido devolviendo el dinero **y** corrigiendo
> el documento fiscal, de modo que la plata y el papel queden atados.

## Actores y disparador

- **Actor principal:** soporte, con autorización de supervisor.
- **Disparadores:** entrega anulada; error de tarifa; reclamo procedente
  ([[CU-52 Atender un reclamo en plazo]]); falla de servicio.

## Precondiciones

1. Existe [[devengo_comision]] en estado `COBRADO` o `COBRADO_PARCIAL`.
2. El monto a devolver no supera lo efectivamente cobrado (`R-TAR-11`).

## Flujo principal

1. **Primer acto (solicitar).** Se crea [[devolucion_comision]] en estado `SOLICITADA` con
   `motivo` tipificado (`ENTREGA_ANULADA`, `ERROR_DE_TARIFA`, `RECLAMO_PROCEDENTE`,
   `FALLA_DE_SERVICIO`), `monto_devuelto`, `forma` y `solicitada_por` (el actor del token).
   No sale plata ni documento. **Segundo acto (autorizar), otra petición y otra persona:**
   `autorizada_por` es el actor del token de quien autoriza, distinto de `solicitada_por`
   (cuatro ojos, P-13, `R-TAR-22`); recién ahí se ejecuta lo que sigue.
2. Si nace de un reclamo, se enlaza `reclamo_id` (y el reclamo guarda
   `devolucion_comision_id`): un reclamo favorable con monto **exige** devolución
   asociada (`R-CON-04`).
3. **En la misma transacción**:
   - se ejecuta la forma elegida: `ABONO_BILLETERA` crea
     [[transaccion_billetera]] `tipo='DEVOLUCION'`; `COMPENSACION` reduce un
     devengo futuro;
   - `devengo_comision.estado='DEVUELTO'`;
   - se registra el [[asiento_contable]] de reversa del ingreso.
4. Se emite [[nota_credito_debito]] de tipo `CREDITO` sobre la
   [[factura_electronica]] original, con su propio `cuf`, y se enlaza
   `devolucion_comision_id`.
5. Se notifica al usuario con el motivo en lenguaje llano.
6. Si el motivo es `ERROR_DE_TARIFA` o `FALLA_DE_SERVICIO`, se registra
   [[CU-54 Registrar un evento de riesgo operativo]].

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Se intenta devolver más de lo cobrado | Rechazo por `R-TAR-11`, al solicitar y otra vez al autorizar |
| 1a | Quien solicitó intenta autorizar | Rechazo `AP-CU33-04` (`R-TAR-22`); sigue `SOLICITADA` |
| 1b | La persona del cargo no la aprueba | La rechaza con su motivo: queda `RECHAZADA`, sin plata ni documento, y no cambia más (`R-TAR-25`). Se puede pedir otra |
| 1c | Quien la pidió se arrepiente | La retira mientras está `SOLICITADA`; no cuenta como firma |
| 1d | Se autoriza y se rechaza a la vez | Gana una sola; la otra recibe `AP-CU33-05` |
| 4a | La factura estaba `EMITIDA_OFFLINE` sin enviar | Se envía primero y luego se emite la nota de crédito |
| 3a | El usuario cerró su billetera | Se devuelve por transferencia bancaria y se documenta |
| — | Error masivo de tarifa | Se procesa por lote, se abre hallazgo y se comunica proactivamente a los afectados |

## Postcondiciones

- El dinero volvió y el documento fiscal quedó corregido, ambos trazables entre sí.

## Contrato · `openapi/tarifas.yaml`

`listarDevolucionesPendientes` (5.5.0): lo que espera la segunda firma, con lo cobrado, lo ya devuelto y lo que queda. No autoriza nada: al autorizar se comprueba todo otra vez.
`rechazarDevolucionDeComision` (5.5.0): la otra salida de `SOLICITADA`, con motivo de 20 letras o más.

```ts
export const EntradaCU33 = z.object({
  claveIdempotencia: z.string().uuid(),
  devengoId: z.string().uuid(),
  motivo: z.enum(['ENTREGA_ANULADA','ERROR_DE_TARIFA','RECLAMO_PROCEDENTE','FALLA_DE_SERVICIO']),
  montoDevuelto: MontoSchema,
  forma: z.enum(['ABONO_BILLETERA','NOTA_CREDITO','COMPENSACION']),
  reclamoId: z.string().uuid().optional(),
}).strict() // sin autorizadaPor: el solicitante y el autorizante salen del token (contrato 3.0.0)

export const SalidaSolicitudCU33 = z.object({
  devolucionId: z.string().uuid(),
  estado: z.enum(['SOLICITADA','EJECUTADA']),
}).strict()

export const SalidaCU33 = z.object({
  devolucionId: z.string().uuid(),
  notaCreditoId: z.string().uuid().nullable(),
  transaccionId: z.string().uuid().nullable(),
  cuf: z.string().nullable(),
}).strict()

export const ErroresCU33 = {
  EXCEDE_LO_COBRADO: 'AP-CU33-01',
  DEVENGO_NO_COBRADO: 'AP-CU33-02',
  FACTURA_SIN_ENVIAR: 'AP-CU33-03',
  MISMA_PERSONA: 'AP-CU33-04',
  DEVOLUCION_NO_AUTORIZABLE: 'AP-CU33-05',
  BENEFICIARIO_NO_DECIDE: 'AP-CU33-06',
  MOTIVO_INSUFICIENTE: 'AP-CU33-07',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `EXCEDE_LO_COBRADO` | La devolución supera lo efectivamente cobrado (R-TAR-11) |
| `DEVENGO_NO_COBRADO` | No hay nada que devolver |
| `FACTURA_SIN_ENVIAR` | Primero se envía la factura offline y luego la nota |
| `MISMA_PERSONA` | Quien solicitó la devolución no la autoriza (`R-TAR-22`) |
| `BENEFICIARIO_NO_DECIDE` | Quien pagó la comisión recibe la devolución: no la pide ni la autoriza (`R-TAR-24`) |
| `DEVOLUCION_NO_AUTORIZABLE` | No existe o ya no está `SOLICITADA` |
| `MOTIVO_INSUFICIENTE` | El rechazo no explica qué pasó |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularMaximoDevolvible` | Cobrado menos ya devuelto; puro |
| Molécula | `DevolucionRepositorio` | Expediente de la devolución |
| Molécula | `NotaCreditoRepositorio` | Documento fiscal de corrección |
| Organismo | `CU33DevolverComision` | Transacción: devolución, asiento de reversa y nota de crédito |
| Organismo | `CU33RechazarDevolucion` | Transacción: rechazo con motivo y rastro |
| Página | `POST /comisiones/:devengoId/devoluciones` (solicitar) y `POST /comisiones/devoluciones/:devolucionId/autorizacion` (autorizar) | Traducen y delegan, sin lógica |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `comision.devuelta` | Nota de crédito y aviso con el motivo | `SOPORTE` con autorización |
| `riesgo.evento_registrado` | Pérdida operativa si el motivo es error o falla | — |

## Interfaz

- **App:** El abono aparece en el extracto con el motivo escrito.
- **Backoffice:** Formulario de devolución enlazado al reclamo que la origina.

## Restricciones aplicables

`R-TAR-10` · `R-TAR-11` · `R-CON-04` · `R-AUD-01` · `R-AUD-06` · `R-SEG-04` · `R-TAR-18` · `R-TAR-22` · `R-TAR-25`

## Evidencia que deja

[[devolucion_comision]] · [[nota_credito_debito]] · [[transaccion_billetera]] ·
[[asiento_contable]] · [[reclamo_cliente]] (si aplica) · [[evento_riesgo_operativo]]

## Criterios de aceptación

```gherkin
Dado un devengo cobrado por Bs 18
Cuando se devuelven Bs 18 por reclamo procedente
Entonces el devengo queda DEVUELTO
Y existe una nota de crédito con cuf único enlazada a la devolución

Dado un intento de devolver Bs 25 sobre un cobro de Bs 18
Cuando se ejecuta
Entonces la operación se rechaza

Dado un reclamo con resultado FAVORABLE y monto reclamado
Cuando se intenta cerrarlo sin devolución asociada
Entonces el cierre se rechaza (R-CON-04)

Dado un devengo cobrado por Bs 18
Cuando una persona solicita devolver Bs 18
Entonces la devolución queda SOLICITADA sin nota de crédito ni evento

Dado una devolución SOLICITADA
Cuando otra persona la autoriza
Entonces queda EJECUTADA con una nota de crédito y un evento y con dos personas distintas

Dado dos devoluciones SOLICITADAS que juntas superan lo cobrado
Cuando se autoriza la segunda después de la primera
Entonces la segunda se rechaza (R-TAR-11) y sigue SOLICITADA

Dado un devengo cobrado a una persona
Cuando esa persona pide o autoriza su devolución
Entonces se rechaza con AP-CU33-06 y no sale plata ni nota de crédito

Dado una devolución SOLICITADA
Cuando otra persona del cargo la rechaza con su motivo
Entonces queda RECHAZADA sin nota de crédito ni evento y no cambia más

Dada una devolución pedida por un reclamo y otra sin reclamo
Cuando otra persona mira lo pendiente
Entonces solo la primera dice de qué reclamo nació
```

## Ver también

[[CU-14 Reversar una transacción]] · [[CU-19 Reembolsar un pago y atender una disputa]] · [[CU-32 Emitir factura electrónica]] · [[CU-52 Atender un reclamo en plazo]]
