---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-210
criticidad: alta
actores: [Contabilidad, Tesorería]
normas: [Código de Comercio, NIIF]
---

# CU-210 — Anular un documento de compra o de cobro

> **Objetivo.** Que una factura, un pago, una cuenta por cobrar o un cobro mal cargado deje de contar sin
> borrarse, con un motivo, dos personas y su contra-asiento.

## Actores y disparador

- **Actor principal:** quien opera ese documento. Contabilidad, una factura de proveedor; Tesorería, un
  pago, una cuenta por cobrar o un cobro.
- **Disparador:** alguien nota el error y pide anularlo.

## Precondiciones

1. La [[factura_proveedor]], el [[pago_a_proveedor]], la [[cuenta_por_cobrar]] o el [[cobro_cuenta_por_cobrar]] existe y no está anulada.
2. Una factura no tiene pagos sin anular; una cuenta por cobrar no tiene cobros sin anular.

## Flujo principal

1. Una persona pide la anulación con su motivo: queda una fila en [[anulacion_de_documento]]. En un pago dice
   además cuál de tres casos es: `DINERO_VOLVIO`, con el número de la devolución, `NUNCA_SALIO` o `DATO_EQUIVOCADO`, si salió
   y se cargó mal. En un cobro, `DINERO_VOLVIO` a quien
   lo pagó, con su número, o `NUNCA_ENTRO`.
2. Mientras espera, el documento no se aprueba, no se paga y no se cobra. **Un pago pendiente de anular sigue
   contando como pagado** y un cobro como cobrado, para que no se pague ni se cobre dos veces.
3. **Otra persona** la confirma: queda una fila en [[resolucion_de_anulacion]]. En un pago, tampoco puede ser quien lo
   hizo ni quien cargó la factura; en un cobro, ni quien lo registró ni quien abrió la cuenta.
4. **En la misma transacción**, la factura anulada devuelve a su partida lo que había gastado
   ([[ejecucion_presupuestaria]]), una sola vez y aunque ese mes ya haya cerrado. También se informa `erp.hecho_contable_anulado`, y el libro registra el contra-asiento
   en el mes abierto, citando al original (ADR-096).

## Volver a cargar un pago con un dato equivocado

El dinero salió: lo que está mal es el registro (`R-CTB-57`). Lo pide otra persona que quien lo registró; si no hay otra, quien
lo registró lo deja dicho (`sinOtraPersona`) y lo ve quien confirma, que nunca es quien lo registró. Anulado, **el próximo pago de
esa factura es su corrección**: lleva `reemplaza_a` y puede repetir el comprobante del anulado. Hasta entonces la factura no
admite otro pago ni se anula. Se corrige una sola vez. El libro recibe la reversa del anulado y el hecho del nuevo.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | Ya hay una anulación pedida o confirmada | Se rechaza |
| 3a | Se descarta el pedido | El documento vuelve a valer igual que antes y se puede volver a pedir. La puede descartar quien la pidió |
| 3b | Dos personas confirman a la vez | Queda una; la otra recibe `NADA_QUE_RESOLVER` |
| 3c | El documento es de antes y no dice quién intervino | No se confirma hasta que otra persona reconfirme la factura o la cuenta. Un cobro sin autor no tiene hoy cómo reconfirmarse: queda vigente |
| 4a | El documento nunca se informó al libro | No se informa la anulación: no hay asiento que revertir |
| — | Contabilidad revierte a mano el asiento de un documento que aquí sigue vigente | El control diario lo cuenta (`revertido_en_libro`) hasta que el documento también se anule |
| — | Se vuelve a cargar una factura anulada con el mismo número | Entra como su corrección (`correccion_de`), una sola vez |
| — | Se quiere reusar el comprobante de un pago anulado | Se rechaza: sigue ocupado, salvo para volver a cargar ese mismo pago (`DATO_EQUIVOCADO`) |
| — | Dos personas vuelven a cargar el mismo pago a la vez | Queda uno; al otro se le rechaza |
| — | Lo equivocado era la factura a la que se cargó | No se corrige por acá: el comprobante solo se libera para la misma factura |

## Postcondiciones

- El documento original no cambió; dice quién pidió anularlo, por qué y quién lo confirmó.
- Al anular un pago, la factura recupera ese saldo. Al anular un cobro, la cuenta vuelve a deberlo y se puede cobrar de nuevo.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU210 = z.object({
  motivo: z.string().min(1).max(300),
  caso: z.enum(['DINERO_VOLVIO', 'NUNCA_SALIO', 'NUNCA_ENTRO', 'DATO_EQUIVOCADO']).optional(),
  numeroDevolucion: z.string().max(40).optional(),
  sinOtraPersona: z.boolean().optional(),
}).strict()

export const SalidaCU210 = z.object({
  anulacionId: z.string().uuid(),
}).strict()

export const ErroresCU210 = {
  DOCUMENTO_INEXISTENTE: 'AP-CU210-01',
  ANULACION_YA_PEDIDA: 'AP-CU210-02',
  DOCUMENTO_CON_MOVIMIENTOS: 'AP-CU210-03',
  MISMA_PERSONA: 'AP-CU210-04',
  FALTAN_DATOS: 'AP-CU210-05',
  NADA_QUE_RESOLVER: 'AP-CU210-06',
  DOCUMENTO_ANULADO: 'AP-CU210-07',
  CORRECCION_NO_ADMITIDA: 'AP-CU210-08',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU210-09',
  DEVOLUCION_REPETIDA: 'AP-CU210-10',
  SIN_AUTOR_CONOCIDO: 'AP-CU210-11',
  YA_CORREGIDO: 'AP-CU210-12',
  LO_PIDE_OTRA: 'AP-CU210-13',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `DOCUMENTO_INEXISTENTE` | No existe, o ya nació anulado |
| `ANULACION_YA_PEDIDA` | Ya tiene una anulación pedida o confirmada |
| `DOCUMENTO_CON_MOVIMIENTOS` | La factura tiene pagos sin anular o uno por volver a cargar, o la cuenta tiene cobros sin anular |
| `MISMA_PERSONA` | Confirma quien la pidió, quien hizo el pago o cargó la factura, o quien registró el cobro o abrió la cuenta |
| `FALTAN_DATOS` | Falta el motivo; en un pago o un cobro, el caso o el número de la devolución |
| `NADA_QUE_RESOLVER` | No hay una anulación esperando, u otra persona ya respondió |
| `DOCUMENTO_ANULADO` | Se quiere aprobar, pagar o cobrar un documento anulado o con la anulación pedida |
| `CORRECCION_NO_ADMITIDA` | La factura corrige a una que no está anulada |
| `FILTRO_DE_LISTADO_INVALIDO` | El cursor del listado de pendientes llega a medias |
| `DEVOLUCION_REPETIDA` | Ese número de devolución del banco ya respalda otra anulación |
| `SIN_AUTOR_CONOCIDO` | No consta quién cargó la factura del pago, quién registró el cobro o quién abrió su cuenta |
| `YA_CORREGIDO` | El pago ya es la corrección de otro |
| `LO_PIDE_OTRA` | Pide corregir el pago quien lo registró, sin decir que no hay otra persona |

Las rutas son una por documento, `POST …/anulacion` y `POST …/anulacion/resolucion`, para que cada una exija el permiso
de quien lo opera. `GET /erp/anulaciones-pendientes` devuelve la cola, de la más vieja a la más nueva.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `RechazoDeAnulacion` | Del código de la base al mensaje |
| Molécula | `AnulacionesRepositorio` | Alta de pedidos y resoluciones, y la cola |
| Organismo | `CU210AnularDocumento` | La transacción: pedir, resolver e informar al libro |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `erp.hecho_contable_anulado` | El contra-asiento en `nucleo-financiero` | `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR` (factura), `CONTABILIDAD_ERP_PAGAR` (pago) o `CONTABILIDAD_ERP_COBRAR` (cuenta por cobrar y cobro) |

## Interfaz

- **App:** No tiene pantalla: es gestión interna.
- **Backoffice:** «Pedir anulación» en cada factura, en cada pago (cajón «Pagos» de la factura), en cada cuenta por
  cobrar y en cada cobro (cajón «Cobros» de la cuenta). La pestaña «Anulaciones» de Compras y de Cobros muestra la cola: otra persona confirma o descarta, y quien
  la pidió solo puede retirarla.

## Restricciones aplicables

`R-CTB-18` · `R-CTB-57`

## Evidencia que deja

[[anulacion_de_documento]] · [[resolucion_de_anulacion]] · [[ejecucion_presupuestaria]]

## Criterios de aceptación

```gherkin
Dada una factura que gastó su partida
Cuando se anula y se carga su corrección
Entonces la partida queda con un solo gasto

Dada una factura de un mes que ya cerró
Cuando se anula
Entonces su partida recupera lo gastado una sola vez

Dada una anulación descartada
Cuando se mira el presupuesto
Entonces el gasto sigue

Dado un pago que nunca salió
Cuando una persona pide anularlo y otra lo confirma
Entonces la factura recupera su saldo, el pago sigue registrado y el libro recibe un solo hecho para revertir

Dada una anulación pedida por Ana
Cuando la confirma Ana, quien hizo el pago o quien cargó la factura
Entonces el sistema devuelve MISMA_PERSONA y el pago sigue vigente

Dada una factura con un pago vigente
Cuando se pide anularla
Entonces el sistema devuelve DOCUMENTO_CON_MOVIMIENTOS hasta que se anule el pago

Dada una factura anulada
Cuando se carga otra con el mismo número
Entonces entra como su corrección, una sola vez, y la anulada no se toca

Dada una cuenta por cobrar mal abierta
Cuando una persona pide anularla y otra lo confirma
Entonces no se cobra más, y con cobros registrados no se anula

Dado un cobro que nunca entró
Cuando una persona pide anularlo y otra lo confirma
Entonces la cuenta vuelve a deberlo, el cobro sigue registrado y el libro recibe un solo hecho para revertir

Dada una anulación de cobro pedida por Ana
Cuando la confirma Ana, quien registró el cobro o quien abrió la cuenta
Entonces el sistema devuelve MISMA_PERSONA y el cobro sigue vigente

Dado un pago que salió y se cargó con un dato equivocado
Cuando se anula entre dos personas y se vuelve a cargar con su comprobante
Entonces el nuevo dice a cuál reemplaza, el anulado se sigue viendo y el libro recibe la reversa de uno y el hecho del otro

Dado un pago anulado por un dato equivocado
Cuando se paga otra cosa antes de volver a cargarlo
Entonces se rechaza, la factura no se anula y su comprobante no sirve para otra

Dado un pago que ya es la corrección de otro
Cuando se pide corregirlo de nuevo
Entonces el sistema devuelve YA_CORREGIDO y su comprobante no se libera otra vez

Dado un pago mal cargado
Cuando pide corregirlo quien lo registró
Entonces el sistema devuelve LO_PIDE_OTRA, salvo que deje dicho que no hay otra persona, y la confirma alguien que no fue
```

## Ver también

[[CU-103 Registrar y pagar una factura de proveedor]] · [[CU-104 Cobrar una cuenta por cobrar]] · [[CU-24 Registrar el asiento contable de una operación]] · [[CU-211 Fijar el tope de la segunda aprobación]] · [[CU-212 Guardar el archivo de una factura]]
