---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-104
criticidad: alta
actores: [Sistema, Tesorería]
normas: [Ley 393 (libros y conservación), NIIF]
---

# CU-104 — Cobrar una cuenta por cobrar

> **Objetivo.** Que todo lo que un tercero le debe a la empresa —sin importar
> si es un aporte del pasanaku o la liquidación de publicidad de un
> anunciante— se cobre y se contabilice por el mismo camino disciplinado.

## Actores y disparador

- **Actor principal:** el sistema (genera la cuenta por cobrar), Tesorería
  (registra el cobro).
- **Disparadores:** cualquier hecho que genere una obligación de cobro fuera del
  circuito de billetera del pasanaku — hoy, el cierre de una
  [[factura_publicidad]] (ver [[CU-114 Liquidar y facturar el gasto publicitario]]).

## Precondiciones

1. Existe el hecho de origen (`origen_tipo`/`origen_id`) que justifica el cobro.

## Flujo principal

1. El sistema crea [[cuenta_por_cobrar]] con `origen_tipo`, `origen_id`, `monto`,
   `moneda` y `estado = 'PENDIENTE'`.
2. Tesorería registra el [[cobro_cuenta_por_cobrar]] cuando el tercero paga,
   total o parcialmente.
3. **En la misma transacción**: se actualiza `monto_cobrado`/`saldo_pendiente`
   de la cuenta por cobrar, se genera el [[asiento_contable]] del ingreso
   (`DEBE` banco/caja, `HABER` cuentas por cobrar), y si `saldo_pendiente = 0`,
   `estado = 'COBRADA'`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 2a | Cobro parcial | `estado = 'COBRADA_PARCIAL'`; admite más de un `cobro_cuenta_por_cobrar` |
| — | El tercero no paga después de vencido el plazo razonable (política comercial) | Contabilidad puede marcar `estado = 'INCOBRABLE'` con motivo, sin borrar el registro |
| — | Se registra un cobro mayor al `saldo_pendiente` | Se rechaza: el excedente no se acredita automáticamente a otra cuenta |
| — | Publicidad corrige una factura todavía no cobrada, con dos personas ([[CU-114 Liquidar y facturar el gasto publicitario]]) | Entra una `nota_de_credito`: baja el saldo sin tocar la cuenta, y el libro hace el asiento inverso. Si cubre toda la cuenta, `estado = 'ACREDITADA'` |
| — | La nota de crédito dejaría un saldo a favor porque ya hay un cobro | No entra: va a la cola muerta y decide Contabilidad (`docs/operacion/facturacion-de-publicidad.md`) |
| — | El período contable vigente está cerrado al momento del cobro | El asiento del cobro se registra en el período abierto actual, nunca retroactivo |

## Postcondiciones

- Toda plata que un tercero externo le debe a la empresa queda con estado
  verificable: pendiente, cobrada parcial, cobrada, acreditada, o declarada incobrable con
  motivo — nunca "se perdió de vista".

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU104 = z.object({
  cuentaPorCobrarId: z.string().uuid(),
  monto: MontoSchema,
  formaCobro: z.enum(['TRANSFERENCIA', 'QR', 'TARJETA', 'EFECTIVO']),
}).strict()

export const SalidaCU104 = z.object({
  cobroId: z.string().uuid(),
  saldoPendiente: MontoSchema,
  estado: z.enum(['PENDIENTE', 'COBRADA_PARCIAL', 'COBRADA', 'INCOBRABLE', 'ACREDITADA']),
}).strict()

export const ErroresCU104 = {
  CUENTA_INEXISTENTE: 'AP-CU104-01',
  MONTO_MAYOR_AL_SALDO: 'AP-CU104-02',
  CUENTA_YA_INCOBRABLE: 'AP-CU104-03',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU104-04',
  COBRA_QUIEN_ABRIO: 'AP-CU104-05',
  CLAVE_DE_OTRO_COBRO: 'AP-CU104-06',
  CUENTA_YA_ABIERTA: 'AP-CU104-07',
  CUENTA_NO_COINCIDE_CON_LA_FACTURA: 'AP-CU104-08',
  IMPORTE_NO_ADMITIDO: 'AP-CU104-09',
  CUENTA_POR_CORREGIR: 'AP-CU104-10',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `CUENTA_INEXISTENTE` | El `cuentaPorCobrarId` no existe |
| `MONTO_MAYOR_AL_SALDO` | El cobro excede `saldo_pendiente` |
| `CUENTA_YA_INCOBRABLE` | Se intenta cobrar una cuenta ya marcada `INCOBRABLE` |
| `CUENTA_YA_ABIERTA` | Esa factura de publicidad ya tiene su cuenta, la haya abierto el evento o una persona |
| `CUENTA_NO_COINCIDE_CON_LA_FACTURA` | La factura de publicidad no existe, o es por otro importe u otra moneda |
| — (evento, sin código HTTP) | La cuenta que ya tenía esa factura cobra otro importe u otra moneda: la factura **no** se da por atendida, va a la cola muerta y la resuelve Contabilidad (`docs/operacion/facturacion-de-publicidad.md`) |
| `FILTRO_DE_LISTADO_INVALIDO` | En el listado del backoffice: cursor a medias (`antesDe` sin `antesDeId` o al revés) o un estado fuera del catálogo |
| `IMPORTE_NO_ADMITIDO` | El cobro es de cero, negativo o tiene más de dos decimales |
| `CUENTA_POR_CORREGIR` | Publicidad corrigió la factura de esa cuenta y su nota de crédito todavía no entró (`R-CTB-59`) |
| `COBRA_QUIEN_ABRIO` | Registra el cobro quien abrió la cuenta, o no consta quién la abrió y falta reconfirmarla (`R-CTB-52`) |
| `CLAVE_DE_OTRO_COBRO` | La clave ya se usó para otro cobro de esa cuenta (R-CTB-54) |

**Listado del backoffice (carril A).** `GET /erp/cuentas-por-cobrar` (`listarCuentasPorCobrar`) devuelve las cuentas con cursor `(fechaVencimiento, id)` descendente: origen, tercero por razón social si tiene, monto, cobrado y saldo con su moneda. Lo cobrado, el saldo y el estado se **derivan de `cobro_cuenta_por_cobrar` y de `nota_de_credito`**, igual que al cobrar; `INCOBRABLE` se conserva tal como nació. Exige `CONTABILIDAD_ERP_COBRAR` o `CONTABILIDAD_ERP_REPORTES`. Pagina por cursor keyset con desempate por id (`limite` 1..100, 25 por omisión); un filtro inválido es `AP-CU104-04` y no una lista vacía.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `calcularSaldoPendiente` | `monto - monto_cobrado - acreditado`; puro |
| Molécula | `CuentaPorCobrarRepositorio` | Alta y actualización de saldo |
| Molécula | `CobroCuentaPorCobrarRepositorio` | Alta append-only del cobro |
| Organismo | `CU104RegistrarCobro` | Transacción de cobro + asiento |
| Página | `apps/backoffice` — cuentas por cobrar | Listado con origen, saldo y acción de registrar cobro |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `cuenta_por_cobrar.creada` | Aparece en el panel de cuentas por cobrar | Interno |
| `cuenta_por_cobrar.cobrada` | Genera el asiento del ingreso | `CONTABILIDAD_ERP_COBRAR` |
| — (trabajo diario `erp-control-libro`) | Informa al libro lo aprobado, pagado, abierto y cobrado que no se informó, vuelve a mandar lo que quedó sin asiento y cuenta cuánto falta | — |
| — (oye `publicidad.factura_publicidad_corregida`) | Emite la nota de crédito, una por corrección, y `erp.hecho_contable` con `NOTA_DE_CREDITO_EMITIDA` | — |
| — (listado `listarCuentasPorCobrar`) | — | `CONTABILIDAD_ERP_COBRAR` o `CONTABILIDAD_ERP_REPORTES` |

## Interfaz

- **App:** No tiene pantalla: el anunciante ve su factura por su propio canal
  (módulo 14), no el detalle contable interno.
- **Backoffice:** Cuentas por cobrar con origen, antigüedad de saldo y acción de
  registrar cobro.

  Si el ambiente todavía no registra cobros, el listado trae `cobroHabilitado: false`: la pantalla lo dice y no ofrece la acción.
  Lo decide `aportaya.erp.dinero.habilitado`, que se enciende junto con las rutas del borde.

## Restricciones aplicables

`R-AUD-01` · `R-AUD-05` · `R-AUD-06` · `R-CTB-06` · `R-CTB-30` · `R-CTB-52` · `R-CTB-53` · `R-CTB-54` · `R-CTB-59`

## Evidencia que deja

[[cuenta_por_cobrar]] · [[cobro_cuenta_por_cobrar]] · [[nota_de_credito]] · `correccion_de_publicidad` · [[asiento_contable]]

## Criterios de aceptación

```gherkin
Dada una corrección cuya nota todavía no entró
Cuando Tesorería quiere cobrar la cuenta vieja
Entonces el sistema devuelve CUENTA_POR_CORREGIR; con la nota adentro ya no queda nada que cobrar

Dada una cuenta_por_cobrar pendiente con origen_tipo FACTURA_PUBLICIDAD
Cuando Tesorería registra un cobro por el monto total
Entonces la cuenta pasa a estado COBRADA y queda su asiento contable enlazado

Dada una cuenta_por_cobrar con saldo_pendiente de 500
Cuando se intenta registrar un cobro de 800
Entonces el sistema devuelve MONTO_MAYOR_AL_SALDO

Dada una cuenta_por_cobrar marcada INCOBRABLE
Cuando se intenta registrar un cobro sobre ella
Entonces el sistema devuelve CUENTA_YA_INCOBRABLE

Dada una cuenta por cobrar pendiente
Cuando Tesorería registra un cobro de cero, negativo o con tres decimales
Entonces el sistema devuelve IMPORTE_NO_ADMITIDO y no queda cobro

Dada una cuenta de una factura de publicidad que otra persona aprobó corregir
Cuando llega la corrección
Entonces la cuenta queda ACREDITADA sin saldo, no se toca, y el libro recibe su hecho una vez

Dada una cuenta ya cobrada en parte
Cuando la nota dejaría un saldo a favor
Entonces no entra hasta que Contabilidad decida, y entra si el cobro se anula

# Listado del backoffice (backoffice carril A)
Dada una cuenta por cobrar cobrada en parte y otra incobrable
Cuando Tesoreria lista las cuentas por cobrar
Entonces ve COBRADA_PARCIAL con el saldo derivado de sus cobros, y la incobrable sigue INCOBRABLE

Dada una cuenta cobrada entera y otra pendiente
Cuando Tesoreria filtra por estado o corta la pagina en la cobrada
Entonces la cobrada figura COBRADA con saldo cero, la pendiente sigue PENDIENTE y el cursor no repite la fila en la que se corto

Dada la cuenta de una factura de publicidad
Cuando se confirma su anulación
Entonces publicidad recibe el aviso; pedida y sin confirmar, no

Dada una cuenta ya anulada
Cuando llega la nota de su corrección
Entonces queda atendida sin emitirla y el aviso se repite
```

## Ver también

[[CU-114 Liquidar y facturar el gasto publicitario]] · [[CU-210 Anular un documento de compra o de cobro]]
