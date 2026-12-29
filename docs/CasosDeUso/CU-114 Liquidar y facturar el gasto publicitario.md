---
tags:
  - caso-uso
  - modulo/14-publicidad-campanas
codigo: CU-114
criticidad: alta
actores: [Sistema, Contabilidad]
normas: [SIN facturación en línea, Ley 393]
---

# CU-114 — Liquidar y facturar el gasto publicitario

> **Objetivo.** Que el gasto de un anunciante en un período se cobre por el
> mismo camino riguroso que cualquier otro ingreso de la empresa, sin inventar
> un tercer sistema de facturación.

## Actores y disparador

- **Actor principal:** el sistema, en la corrida periódica de liquidación;
  Contabilidad supervisa.
- **Disparadores:** cierre de un período de facturación (mensual) de una
  [[cuenta_publicitaria]] con consumo registrado.

## Precondiciones

1. Existen [[impresion_anuncio]] y/o [[clic_anuncio]] con `costo` acumulado en
   el período para esa `cuenta_publicitaria`.

## Flujo principal

1. El sistema suma el `costo` de todas las [[impresion_anuncio]] y
   [[clic_anuncio]] del período, agrupado por `cuenta_publicitaria_id`.
2. Se crea [[factura_publicidad]] con `periodo` (`YYYY-MM`), `monto_total`,
   `moneda` y estado `GENERADA`, y una [[linea_factura_publicidad]] por campaña. El
   total es el acumulado de la cuenta redondeado una vez, menos lo ya facturado: una
   campaña que cruza meses nunca suma más que su gasto ni que su presupuesto. Las
   fracciones de centavo pasan a la factura siguiente. Los centavos que sobran del
   reparto van de a uno a las campañas de mayor consumo (a igual consumo, por
   identificador): la suma de las líneas es el total.
3. Se emite la [[factura_electronica]] (módulo 11) como comprobante fiscal,
   enlazada por `factura_electronica_id`; `estado = 'FACTURADA'`.
4. En la misma transacción de la factura se guarda en el outbox
   `publicidad.factura_publicidad_generada`. `erp` lo consume y abre la
   [[cuenta_por_cobrar]] (módulo 13) con `origen_tipo = 'FACTURA_PUBLICIDAD'` y
   `origen_id` apuntando a esta factura. Una sola por factura, aunque el mensaje se
   repita. El asiento del ingreso nace al cobrar, no acá.
5. Cuando el anunciante paga, el cobro sigue el camino de
   [[CU-104 Cobrar una cuenta por cobrar]]; al cobrarse por completo,
   `factura_publicidad.estado = 'COBRADA'`.

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El período no tuvo ningún consumo | No se genera `factura_publicidad`: no hay obligación de facturar cero |
| 3a | La emisión de `factura_electronica` falla ante el SIN | `factura_publicidad` queda `GENERADA` sin avanzar a `FACTURADA`; se reintenta, mismo patrón que [[CU-32 Emitir factura electrónica]] |
| — | El anunciante alcanza `limite_gasto_mensual` a mitad de mes | La entrega se detiene (ver [[CU-113 Entregar un anuncio y medir su desempeño]]), pero la liquidación del consumo ya generado sigue este mismo flujo |
| 4a | `erp` está caído o apagado para estas facturas | El evento espera; la factura ya existe y la cuenta se abre al volver |
| 4b | Alguien ya abrió a mano la cuenta de esa factura | `erp` no abre otra: lo decide su base (ver CU-104) |
| 0a | El mes no terminó (se cierra una hora después de la medianoche del último día, hora de La Paz) | `PERIODO_SIN_CERRAR`: hay una factura por mes, y lo consumido después no se cobraría nunca |
| 0b | Entra consumo de un mes después de liquidarlo | La factura emitida no se toca. Va en la factura siguiente de la cuenta, en una línea que dice de qué mes es (`periodo_consumo`). Si no hay otro consumo, se factura solo |
| 0c | Hay una cuenta por cobrar de la factura por otro importe u otra moneda | La base no la deja abrir (R-PUB-52) |
| 1b | Hay consumo en una moneda distinta a la de la cuenta | `CONSUMO_EN_OTRA_MONEDA`: no se convierte ni se suma; se corrige antes de facturar |
| — | Se detecta un cobro duplicado del proveedor de pago | Se trata igual que cualquier otro pago duplicado: se concilia y se revierte el excedente, no se acredita dos veces |

## Corregir una factura no cobrada

La factura es append-only. Se corrige con una nota de crédito por su total (`R-PUB-53`), entre dos personas con el permiso
de liquidar:

1. Una la pide con un motivo (`POST /publicidad/facturas/{facturaId}/correcciones`): queda `PENDIENTE` y nada cambia.
2. Otra la aprueba o la rechaza (`POST /publicidad/correcciones-de-factura/{notaId}/resolucion`).
3. Aprobada, se publica `publicidad.factura_publicidad_corregida` para que `erp` baje la cuenta por cobrar.
4. Cuando `erp` confirma que la nota entró (`erp.nota_de_publicidad_emitida`), la factura deja de contar como cobrada y el
   consumo que sí correspondía entra en la factura siguiente. Si la nota no entra (por ejemplo, ya estaba cobrada), no se
   vuelve a facturar nada y lo resuelve Contabilidad.

| Si | Entonces |
|---|---|
| La factura no existe | `AP-CU114-12` |
| Ya tiene un cobro en `erp` | `AP-CU114-13`: lo resuelve Contabilidad |
| Ya tiene una nota pendiente o aprobada | `AP-CU114-14` |
| Quien la pidió intenta resolverla | `AP-CU114-15` |
| No hay una nota pendiente con ese identificador | `AP-CU114-16` |
| Tiene comprobante fiscal y todavía no se puede emitir su nota | `AP-CU114-19`: lo resuelve Contabilidad |

Publicidad sabe de los cobros por `erp.cuenta_de_publicidad_abierta` y `erp.cobro_registrado`. Un cobro que todavía no
llegó no frena la aprobación, pero `erp` rechaza la nota y el consumo no se vuelve a facturar.

Anulado en `erp` el último cobro, `erp.cuenta_de_publicidad_sin_cobros` lo avisa y la factura vuelve a poder corregirse.
Una nota que llega sobre una cuenta ya anulada queda atendida, sin efecto.

Si `erp` no avisó la cuenta por cobrar de la factura, no se sabe si se cobró y la corrección se rechaza
(AP-CU114-17). Las facturas cuya cuenta se abrió antes de este cambio quedan así y las resuelve Contabilidad.

**Aprobar nace apagado** (`PUBLICIDAD_APROBAR_CORRECCIONES=false`, AP-CU114-18). Se enciende cuando estén desplegados el
`erp` que consume la corrección y confirma la nota, y este `publicidad`. Pedir y rechazar funcionan igual.

## Control diario

Cada madrugada un proceso compara, sin corregir nada: consumo contra facturado más pendiente por cuenta y mes, y el
gasto cargado a cada campaña al entregar contra la suma de los costos guardados. Deja la métrica
`aportaya.publicidad.liquidacion.control` por hallazgo y un aviso con identificadores. `GET
/publicidad/liquidaciones-pendientes` muestra lo que falta facturar.

## Postcondiciones

- Todo gasto publicitario de un período queda facturado y con seguimiento de
  cobro, sin un sistema de facturación paralelo al que ya usa el resto de la
  empresa.

## Contrato · `openapi/publicidad.yaml`

```ts
export const EntradaCU114 = z.object({
  cuentaPublicitariaId: z.string().uuid(),
  periodo: z.string().regex(/^\d{4}-\d{2}$/),
}).strict()

export const SalidaCU114 = z.object({
  facturaPublicidadId: z.string().uuid(),
  montoTotal: MontoSchema,
  moneda: z.enum(['BOB', 'USD']),
}).strict()

export const ErroresCU114 = {
  SIN_CONSUMO_EN_EL_PERIODO: 'AP-CU114-01',
  PERIODO_YA_LIQUIDADO: 'AP-CU114-02',
  EMISION_FISCAL_FALLIDA: 'AP-CU114-03',
  PERIODO_SIN_CERRAR: 'AP-CU114-04',
  PERIODO_INVALIDO: 'AP-CU114-05',
  CONSUMO_EN_OTRA_MONEDA: 'AP-CU114-06',
  CUENTA_POR_COBRAR_NO_SE_MANDA: 'AP-CU114-07',
  COMPROBANTE_YA_USADO: 'AP-CU114-08',
  COMPROBANTE_NO_CORRESPONDE: 'AP-CU114-09',
  CURSOR_DE_PENDIENTES_INVALIDO: 'AP-CU114-10',
  CUENTA_FACTURADA_DE_MAS: 'AP-CU114-11',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `SIN_CONSUMO_EN_EL_PERIODO` | No hay impresiones ni clics con costo en ese período para esa cuenta |
| `PERIODO_YA_LIQUIDADO` | Ya existe una `factura_publicidad` para esa cuenta y ese período |
| `EMISION_FISCAL_FALLIDA` | El SIN rechazó o no respondió la emisión de `factura_electronica` |
| `PERIODO_SIN_CERRAR` | El mes todavía no terminó |
| `PERIODO_INVALIDO` | El mes no existe (`2026-13`) |
| `CONSUMO_EN_OTRA_MONEDA` | Una impresión o un clic del mes costó en otra moneda que la de la cuenta |
| `CUENTA_POR_COBRAR_NO_SE_MANDA` | El pedido trae `cuentaPorCobrarId`: la cuenta la abre `erp` |
| `COMPROBANTE_YA_USADO` | El comprobante fiscal ya respalda otra factura |
| `COMPROBANTE_NO_CORRESPONDE` | El comprobante es por otro importe u otra moneda, o está anulado o rechazado |
| `CURSOR_DE_PENDIENTES_INVALIDO` | El cursor del listado de pendientes viene a medias |
| `CUENTA_FACTURADA_DE_MAS` | Un mes de la cuenta se facturó por más de lo consumido: no se liquida ningún otro hasta corregirlo con una nota de crédito |

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `sumarConsumoDelPeriodo` | Suma costos de impresión y clic por cuenta publicitaria; puro |
| Molécula | `FacturaPublicidadRepositorio` | Alta y transición de estados |
| Molécula | `CuentaPorCobrarRepositorio` (M13) | Alta de la cuenta por cobrar de origen `FACTURA_PUBLICIDAD` |
| Organismo | `CU114LiquidarPublicidad` | Orquesta suma, factura electrónica y cuenta por cobrar en una transacción |
| Página | `apps/backoffice` — liquidaciones de publicidad | Listado por cuenta publicitaria y período, con estado de cobro |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `factura_publicidad.generada` | Dispara la emisión de la factura electrónica | Interno (worker mensual) |
| `factura_publicidad.facturada` | Crea la cuenta por cobrar del período | Interno |

## Interfaz

- **App:** El anunciante ve su historial de facturas y su estado de cobro en su
  panel.
- **Backoffice:** Liquidaciones de publicidad por período, con acceso directo a
  la cuenta por cobrar asociada.

## Restricciones aplicables

`R-AUD-01` · `R-PUB-06` · `R-PUB-40` · `R-PUB-41` · `R-PUB-42` · `R-PUB-50` · `R-PUB-51` · `R-PUB-52` · `R-PUB-53`

## Evidencia que deja

[[factura_publicidad]] · [[factura_electronica]] · [[cuenta_por_cobrar]]

## Criterios de aceptación

```gherkin
Dada una cuenta_publicitaria con impresiones y clics con costo en un mes ya terminado
Cuando corre la liquidación mensual
Entonces se crea factura_publicidad con el monto total y se avisa a erp para que abra su cuenta_por_cobrar

Dada una cuenta_publicitaria sin ningún consumo en el mes
Cuando corre la liquidación mensual
Entonces no se genera ninguna factura_publicidad para esa cuenta

Dada una factura_publicidad ya generada para una cuenta y un período
Cuando se intenta liquidar ese mismo período de nuevo
Entonces el sistema devuelve PERIODO_YA_LIQUIDADO

Dado un comprobante fiscal que ya respalda una factura_publicidad
Cuando se liquida otro período con el mismo comprobante
Entonces el sistema devuelve COMPROBANTE_YA_USADO y no emite la factura

Dados dos meses sin comprobante fiscal
Cuando se liquidan
Entonces los dos se facturan

Dado un mes ya liquidado que recibe consumo después
Cuando se liquida el mes siguiente
Entonces la factura nueva lo cobra en una línea con su mes y la anterior queda igual

Dada una factura_publicidad sin líneas y más consumo que su total
Cuando se consultan las liquidaciones pendientes
Entonces aparece ese mes con la diferencia y la factura siguiente la cobra

Dada una factura sin cobros con una corrección pedida
Cuando la aprueba otra persona y erp confirma la nota
Entonces la factura no cambia y su consumo vuelve a entrar en la siguiente

Dada una factura con una corrección pendiente
Cuando se pide otra o se resuelve dos veces
Entonces se rechaza, y solo tras un rechazo se puede pedir de nuevo

Dada una corrección pedida
Cuando quien la pidió intenta aprobarla
Entonces la aplicación y la base la rechazan

Dada una factura con un cobro registrado
Cuando se pide o se aprueba su corrección
Entonces se rechaza porque ya tiene cobros

Dado un aviso de erp de que la cuenta de una factura dejó de cobrar
Cuando llega por Kafka, repetido
Entonces la factura queda confirmada una sola vez

Dada una factura con comprobante fiscal
Cuando se pide corregirla
Entonces se rechaza y la resuelve Contabilidad

Dada una factura cobrada
Cuando erp avisa que se anuló el cobro
Entonces se puede volver a pedir su corrección

Dada una factura cobrada
Cuando erp avisa por Kafka que se anuló el cobro
Entonces queda sin cobros

Dada una corrección aprobada que erp no confirma
Cuando la mide un proceso recién arrancado
Entonces informa la corrección sin confirmar
```

## Ver también

[[CU-104 Cobrar una cuenta por cobrar]] · [[CU-113 Entregar un anuncio y medir su desempeño]] · [[CU-32 Emitir factura electrónica]]
