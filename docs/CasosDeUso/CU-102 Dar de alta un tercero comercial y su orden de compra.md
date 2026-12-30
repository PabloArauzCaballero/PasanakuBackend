---
tags:
  - caso-uso
  - modulo/13-contabilidad-erp
codigo: CU-102
criticidad: media
actores: [Contabilidad, Operaciones]
normas: [Código de Comercio, control interno]
---

# CU-102 — Dar de alta un tercero comercial y su orden de compra

> **Objetivo.** Que la empresa pueda comprarle a un proveedor externo (que no es
> un usuario de la plataforma) con una orden autorizada previa a cualquier factura.

## Actores y disparador

- **Actor principal:** Operaciones (solicita), Contabilidad (autoriza).
- **Disparadores:** necesidad de comprar un bien o servicio a un
  [[tercero_comercial]] nuevo o existente.

## Precondiciones

1. Si el tercero no existe, se cuenta con su `numero_documento` (NIT) para el alta.
2. El [[centro_costo]] contra el que se compra, si aplica, existe y está activo.

## Flujo principal

1. Se da de alta el [[tercero_comercial]] con `tipo = 'PROVEEDOR'` (o `'AMBOS'`),
   `numero_documento` único, y estado `ACTIVO`. El mismo documento escrito con otros
   espacios, signos o ceros a la izquierda es el mismo tercero (`R-CTB-04`).
2. Se crea la [[orden_compra]] en estado `BORRADOR`, con `monto_total`, `moneda`
   y el `centro_costo_id` que va a absorber el gasto.
3. Contabilidad aprueba: `orden_compra.estado = 'APROBADA'`, con `aprobada_por`.
4. Al recibir el bien o servicio, la orden pasa a `RECIBIDA_PARCIAL` o
   `RECIBIDA_TOTAL` según corresponda, habilitando la [[factura_proveedor]]
   (ver [[CU-103 Registrar y pagar una factura de proveedor]]).

## Flujos alternativos

| # | Situación | Resultado |
| :-: | --- | --- |
| 1a | El `numero_documento` ya existe | Se reutiliza el tercero existente, no se duplica. La consulta de un proveedor que ya estaba queda en la bitácora |
| 3a | Se intenta aprobar una orden ya `CANCELADA` | Se rechaza |
| — | El tercero se bloquea (`tercero_comercial.estado = 'BLOQUEADO'`) | Ninguna orden de compra nueva puede crearse contra él; las abiertas se resuelven caso por caso |
| — | El proveedor, la orden o la factura es de antes y no dice quién lo cargó | Queda en «Por reconfirmar»: no se aprueba ni se paga hasta que otra persona lo revise y responda por él ([[reconfirmacion_de_autor]], `R-CTB-15`). Quien reconfirma ya no lo aprueba ni lo paga |
| — | Se carga o se cambia la cuenta bancaria del proveedor | La propone una persona y la confirma otra (`R-CTB-60`). Desde ahí hay una espera antes de pagarle; la anterior queda reemplazada, no se borra. Ninguna de las dos personas autoriza lo que se paga en ella |
| — | El pago se vuelve a cargar por un dato equivocado durante la espera | Entra hasta el importe que ya había salido, si fue antes del cambio de cuenta. Por más, espera |
| — | Falta la llave que cifra las cuentas, o nadie definió la espera | No se carga o no se confirma ninguna, y lo dice. El resto anda |
| — | Se recibe menos de lo pedido | La orden queda `RECIBIDA_PARCIAL`; puede generar más de una `factura_proveedor` |

## Postcondiciones

- Toda compra a un tercero externo tiene una orden autorizada antes de que exista
  la obligación de pagarla.

## Contrato · `openapi/erp.yaml`

```ts
export const EntradaCU102 = z.object({
  terceroComercialId: z.string().uuid().optional(),
  terceroNuevo: z.object({
    razonSocial: z.string().max(150),
    numeroDocumento: z.string().max(30),
    email: z.string().email().optional(),
  }).optional(),
  centroCostoId: z.string().uuid().optional(),
  descripcion: z.string().max(300),
  montoTotal: MontoSchema,
}).strict()

export const SalidaCU102 = z.object({
  terceroComercialId: z.string().uuid(),
  ordenCompraId: z.string().uuid(),
  estado: z.string(),
}).strict()

export const ErroresCU102 = {
  TERCERO_BLOQUEADO: 'AP-CU102-01',
  DOCUMENTO_YA_REGISTRADO_A_OTRO_TERCERO: 'AP-CU102-02',
  ORDEN_SIN_APROBACION: 'AP-CU102-03',
  FILTRO_DE_LISTADO_INVALIDO: 'AP-CU102-04',
  MISMO_CREADOR_Y_APROBADOR: 'AP-CU102-05',
  IMPORTE_NO_ADMITIDO: 'AP-CU102-06',
  RECONFIRMACION_NO_ADMITIDA: 'AP-CU102-07',
  ORDEN_REPETIDA: 'AP-CU102-08',
  DOCUMENTO_SIN_IDENTIFICAR: 'AP-CU102-09',
  CUENTA_NO_ADMITIDA: 'AP-CU102-10',
  CUENTA_YA_PROPUESTA: 'AP-CU102-11',
  MISMA_PERSONA_EN_LA_CUENTA: 'AP-CU102-12',
  CUENTA_SIN_RESOLVER: 'AP-CU102-13',
  CUENTAS_NO_DISPONIBLES: 'AP-CU102-14',
  NUMERO_NO_COINCIDE: 'AP-CU102-15',
  MOTIVO_CON_EL_NUMERO: 'AP-CU102-16',
} as const
```

| Error | Cuándo se devuelve |
| --- | --- |
| `TERCERO_BLOQUEADO` | El tercero existe pero está `BLOQUEADO` |
| `DOCUMENTO_YA_REGISTRADO_A_OTRO_TERCERO` | El NIT coincide con un tercero de otra razón social |
| `ORDEN_SIN_APROBACION` | Se intenta recibir o facturar una orden todavía en `BORRADOR` |
| `FILTRO_DE_LISTADO_INVALIDO` | En el listado del backoffice: cursor a medias (`antesDe` sin `antesDeId` o al revés) o un estado fuera del catálogo |
| `MISMO_CREADOR_Y_APROBADOR` | Aprueba la misma persona que creó la orden (`R-CTB-14`), o la orden es anterior a guardar su autor y nadie la reconfirmó |
| `IMPORTE_NO_ADMITIDO` | La orden no es en bolivianos, o su importe no es positivo con hasta dos decimales |
| `RECONFIRMACION_NO_ADMITIDA` | El documento ya tiene autor o no existe, falta el motivo, o esa persona ya aprobó o pagó con él |
| `ORDEN_REPETIDA` | Ya hay una orden de compra con ese número |
| `DOCUMENTO_SIN_IDENTIFICAR` | El documento no tiene letras ni números, o son todos ceros (`R-CTB-04`) |
| `CUENTA_NO_ADMITIDA` | El número no lleva entre 6 y 20 dígitos, falta la entidad o el motivo, o el tercero no es un proveedor |
| `CUENTA_YA_PROPUESTA` | Ese proveedor ya tiene una cuenta esperando respuesta |
| `MISMA_PERSONA_EN_LA_CUENTA` | La confirma quien la propuso |
| `CUENTA_SIN_RESOLVER` | Esa cuenta no existe, es de otro proveedor o ya se respondió |
| `CUENTAS_NO_DISPONIBLES` | 503: falta la llave que las cifra o la espera antes de pagarles |
| `NUMERO_NO_COINCIDE` | Quien confirma escribe un número distinto del propuesto, o ninguno; la cuenta sigue pendiente |
| `MOTIVO_CON_EL_NUMERO` | El motivo o la entidad traen el número de la cuenta; no se guarda |

**Listado del backoffice (carril A).** `GET /erp/ordenes-de-compra` (`listarOrdenesDeCompra`) devuelve las órdenes de la más reciente a la más antigua (cursor `(creadaEn, id)`), con número, proveedor por razón social, centro de costo, estado y monto con moneda. No devuelve la descripción libre de la orden ni el documento o el contacto del tercero (respuesta mínima). Quien registra facturas la lee porque factura contra la orden. Exige `CONTABILIDAD_ERP_COMPRAS`, `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR` o `CONTABILIDAD_ERP_REPORTES`. Pagina por cursor keyset con desempate por id (`limite` 1..100, 25 por omisión); un filtro inválido es `AP-CU102-04` y no una lista vacía.

**Proveedores.** `GET /erp/proveedores` (`listarProveedores`) devuelve a quienes se les compra (`PROVEEDOR` y `AMBOS`), del más nuevo al más viejo, por cursor `(creadoEn, id)`. Se busca por razón social, sin acentos ni mayúsculas. El documento no viaja en la dirección ni sale entero: solo sus últimos tres caracteres. Exige los mismos permisos que las órdenes.

**Cuenta bancaria.** `GET /erp/terceros/{terceroId}/cuentas` (`listarCuentasDeProveedor`) devuelve las últimas veinte: del número, solo sus últimos cuatro dígitos. `POST` en la misma ruta (`proponerCuentaDeProveedor`) propone una y `POST …/{cuentaId}/resolucion` (`resolverCuentaDeProveedor`) la confirma o la descarta. Las dos exigen `CONTABILIDAD_ERP_COMPRAS` o `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR`; la lectura, también `CONTABILIDAD_ERP_PAGAR` o `CONTABILIDAD_ERP_REPORTES`. El número se guarda cifrado y ninguna ruta lo devuelve entero: quién puede leerlo para hacer la transferencia está por definir. La espera se fija en `ERP_ESPERA_CUENTA_PROVEEDOR` y no tiene valor supuesto.

**Documentos sin autor.** `GET /erp/documentos-sin-autor` (`listarDocumentosSinAutor`) devuelve los proveedores, órdenes y facturas con saldo que no dicen quién los cargó, por cursor `(documentoTipo, documentoId)`. `POST /erp/documentos-sin-autor/{documentoTipo}/{documentoId}/reconfirmacion` (`reconfirmarAutor`) la hace el sujeto del token, con un motivo. Exige `CONTABILIDAD_ERP_COMPRAS` o `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR`; la lectura, también `CONTABILIDAD_ERP_REPORTES`.

## Descomposición atómica

| Nivel | Pieza | Responsabilidad |
| --- | --- | --- |
| Átomo | `validarDocumentoTercero` | Formato de NIT; puro |
| Molécula | `TerceroComercialRepositorio` | Alta y bloqueo de terceros |
| Molécula | `OrdenCompraRepositorio` | Alta, aprobación y recepción de órdenes |
| Molécula | `CuentasDeProveedorRepositorio` | Alta de cuentas y sus respuestas |
| Organismo | `CU102CuentaDeProveedor` | Cifra, propone y resuelve la cuenta |
| Organismo | `CU102AltaTerceroYOrden` | Transacción de alta de tercero + orden |
| Página | `apps/backoffice` — pantalla de proveedores y órdenes de compra | Alta de tercero, listado de órdenes por estado |

## Eventos, trabajos y permisos

| Emite | Dispara | Exige |
| --- | --- | --- |
| `orden_compra.aprobada` | Habilita registrar la factura del proveedor | `CONTABILIDAD_ERP_COMPRAS` |
| `tercero_comercial.bloqueado` | Impide nuevas órdenes contra ese tercero | `CONTABILIDAD_ERP_COMPRAS` |
| — (listados `listarOrdenesDeCompra` y `listarProveedores`) | — | `CONTABILIDAD_ERP_COMPRAS`, `CONTABILIDAD_ERP_CUENTAS_POR_PAGAR` o `CONTABILIDAD_ERP_REPORTES` |

## Interfaz

- **App:** No tiene pantalla: gestión administrativa interna.
- **Backoffice:** «Proveedores», con su alta: si el documento ya estaba, dice de quién es y no crea otro. Desde cada uno se abre su cuenta
  bancaria: la vigente, la que espera y quién falta que responda. «Órdenes de
  compra», con filtro por estado y centro de costo, y la orden nueva, que elige el proveedor por su nombre. Cada orden
  dice cuánto le queda por facturar, y quien la creó no ve «Aprobar».

## Restricciones aplicables

`R-CTB-04` · `R-CTB-14` · `R-CTB-15` · `R-CTB-60`

Es compra administrativa de la empresa a un tercero, fuera del circuito de
custodia del pasanaku: no aplican las restricciones de billetera.

## Evidencia que deja

[[tercero_comercial]] · [[orden_compra]] · [[reconfirmacion_de_autor]] · [[cuenta_de_proveedor]] ·
[[resolucion_de_cuenta_de_proveedor]]

## Criterios de aceptación

```gherkin
Dado un NIT que no existe en tercero_comercial
Cuando se da de alta un proveedor nuevo con ese NIT
Entonces se crea tercero_comercial en estado ACTIVO

Dada una factura de antes que no dice quién la cargó
Cuando se la quiere aprobar o pagar
Entonces el sistema devuelve SIN_AUTOR_CONOCIDO hasta que otra persona la reconfirme

Dado un proveedor de antes que no dice quién lo dio de alta
Cuando otra persona lo reconfirma
Entonces sus facturas se aprueban y se pagan, pero no por ella

Dada una factura cargada en un mes que después cerró
Cuando otra persona la aprueba
Entonces queda aprobada, cita su fecha original y no toca lo sellado

Dada una orden_compra en estado BORRADOR
Cuando la aprueba otra persona que quien la creó
Entonces pasa a estado APROBADA con aprobada_por registrado

Dado un tercero_comercial en estado BLOQUEADO
Cuando se intenta crear una orden_compra nueva contra él
Entonces el sistema rechaza la operación

Dada una cuenta nueva propuesta por Ana
Cuando la confirma Ana
Entonces el sistema devuelve MISMA_PERSONA_EN_LA_CUENTA; con otra persona queda confirmada y empieza la espera

Dada una cuenta propuesta
Cuando quien confirma escribe otro número, o ninguno
Entonces el sistema devuelve NUMERO_NO_COINCIDE y sigue pendiente; descartar no lo pide

Dado un motivo o una entidad que traen el número, con o sin separadores
Cuando se propone
Entonces el sistema devuelve MOTIVO_CON_EL_NUMERO y no guarda nada

Dado un proveedor con su cuenta vigente
Cuando se confirma otra
Entonces la anterior queda reemplazada, no se borra, y la espera empieza de nuevo; si se descarta, sigue la de antes

Dada una cuenta con su número
Cuando se guarda
Entonces queda cifrada, atada a su fila, y nadie recibe más que sus últimos cuatro dígitos

Dado un número que no es de una cuenta, o un tercero que no es proveedor
Cuando se propone
Entonces el sistema devuelve CUENTA_NO_ADMITIDA

Dado un servidor sin la llave o sin la espera definida
Cuando se carga o se confirma una cuenta
Entonces el sistema devuelve CUENTAS_NO_DISPONIBLES y no escribe; descartar se puede

# Listado del backoffice (backoffice carril A)
Dados dos proveedores, un cliente y un nombre con acentos
Cuando Compras busca sin acentos ni mayusculas
Entonces encuentra solo al proveedor, con el final de su documento y nada mas de el

Dado un documento que ya es de un proveedor
Cuando se lo carga con otra razon social
Entonces no se crea otro y la respuesta dice cual es la registrada

Dada una orden aprobada con una factura vigente y otra anulada
Cuando Contabilidad mira la lista de ordenes
Entonces ve cuanto queda por facturar y si la creo ella

Dadas tres ordenes de compra creadas una tras otra
Cuando Contabilidad las recorre de a dos
Entonces van de la mas reciente a la mas antigua, con proveedor y monto en cadena, sin repetir ninguna

Dada una orden aprobada y otra en borrador
Cuando Compras filtra por BORRADOR
Entonces solo ve la que falta aprobar
```

## Ver también

[[CU-103 Registrar y pagar una factura de proveedor]]

## Contratos con proveedores

Un contrato registra número, objeto, vigencia y monto opcional; no se edita: se reemplaza por otro del mismo proveedor
(`R-CTB-64`). La pantalla marca los vencidos y los que vencen dentro del plazo configurado (30 días, provisorio). No envía mensajes.
