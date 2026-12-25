---
tags:
  - arquitectura
  - adr
  - erp
  - contabilidad
  - backoffice
titulo: "ADR-096 — ERP comercial: sobre los servicios existentes, con un asiento por documento"
estado: propuesta
fecha: 2026-12-25
---

# ADR-096 — ERP comercial sobre los servicios existentes

> Pedido del usuario (2026-12-25): «un erp tal como lo hemos propuesto siempre, que es el backoffice pero comercial», con
> usuarios por función y registros contables automáticos. **Propuesta**: R6 la aprobó con condiciones,
> incorporadas acá; falta R1 en importes y asientos.

## Contexto

`erp` tiene CU-100 a CU-106, pero sus eventos no los consume nadie: ningún documento llega al libro. `factura_proveedor`,
`pago_a_proveedor`, `cuenta_por_cobrar` y `cobro_cuenta_por_cobrar` son *append-only*, así que no se puede completar después ni la
aprobación ni el asiento. ADR-057 y ADR-065 ya ubicaron al negocio en `publicidad`; el libro es de `nucleo-financiero`.

## Decisión

1. **Sin servicio ni aplicación nuevos.** Compras, cobranza, presupuesto, bancos propios, activos, cierre y seguimiento
   comercial (contactos, tareas, metas) van en `erp`. El negocio, su contrato y sus campañas siguen en `publicidad`. Las pantallas
   van en `apps/backoffice`, con entradas de menú por función.
2. **Cada paso de un documento es una fila nueva, no un cambio.** La aprobación, la anulación y el enlace con el asiento son
   tablas a las que solo se agrega. El estado se deriva de esas filas.
3. **`erp` informa el hecho; el libro decide el asiento** (acordado con E15, ADR-097). El hecho sale por *outbox* en la transacción
   del documento: tipo de hecho, `origenTipo`, `origenId`, fecha, moneda, importes por concepto, centro de costo y, si anula, el
   origen que anula. El libro registra una vez por (`origenTipo`, `origenId`, tipo de hecho) y responde con
   `nucleo_financiero.asiento_registrado` o `asiento_reversado`. `erp` guarda el enlace, deduplicado por mensaje. Una anulación que
   llega antes que su original **espera**: ni se descarta ni se asienta sola.
4. **Personas distintas, comprobado contra la persona**, aunque reúna dos roles; un *trigger* lo repite en la base. Los permisos los
   define E13.

   | Paso | No lo hace quien… |
   | --- | --- |
   | Aprobar la orden | la pidió |
   | Aprobar la factura | la cargó, pidió su orden o dio de alta al proveedor |
   | Firma extra | cargó o aprobó la factura |
   | Pagar | cargó o aprobó la factura, dio la firma extra o dio de alta al proveedor |
   | Anular un pago | pagó o cargó la factura |

   La firma extra se pide por encima de un tope configurable. **Sin tope cargado, se pide siempre**: una compra necesita entonces
   cuatro personas. Un documento viejo sin autor conocido no se aprueba ni se paga; se anula entre dos personas, una lo pide y otra
   lo confirma, y se carga de nuevo.
5. **Importe con su moneda, y por ahora solo en bolivianos.** El plan de cuentas no tiene cuentas en dólares y el libro las
   rechaza. Una orden o una factura en otra moneda se rechaza al cargarla, hasta que Contabilidad defina el tipo de cambio, su
   fecha, su fuente y la cuenta de la diferencia. El hecho lleva siempre su moneda. No hay reparto ni redondeo: un importe con más
   de dos decimales se rechaza, y el detalle de un hecho suma exactamente su total.
6. **Lo que depende de Contabilidad es configurable y se marca provisorio.** En producción no arranca sin su confirmación.

### Comprar y pagar: casos que la base tiene que sostener

| Caso | Qué pasa |
| --- | --- |
| Dos pagos a la vez por el total | Candado por factura (ADR-093): entra uno; el otro recibe el rechazo por saldo |
| Reintento con la misma clave | Devuelve el mismo pago |
| Otra clave, mismo comprobante | Rechazado. Todo pago lleva número: el de operación si es transferencia, el del cheque, o el del recibo firmado si es efectivo. Es único por cuenta de origen y forma de pago, y el de un pago anulado **sigue ocupado** |
| La misma factura cargada dos veces | Rechazada. El número de factura, el documento del proveedor y el comprobante se comparan normalizados: sin espacios ni signos, en mayúsculas y sin ceros a la izquierda |
| Volver a cargar una factura anulada | Se admite como corrección, solo si la anterior está anulada |
| Varias facturas contra una orden | La orden se bloquea y se compara la suma de las no anuladas (R-CTB-13) |
| Anular un pago | Dice cuál de dos casos es. «El dinero volvió»: exige el número de la devolución. «Nunca salió»: queda pendiente hasta que otra persona lo confirma con motivo, y con «Bancos», contra el extracto |
| Anular una factura | Una vez y con motivo. Con pagos vigentes o anulaciones de pago pendientes, se rechaza. Toma el mismo candado que pagar |
| El período del documento está cerrado | El contra-asiento va en el período abierto y cita al original |
| Cerrar el mes mientras entra un documento | Los dos toman el mismo candado del período: el documento entra antes y se controla, o recibe «período cerrado» |
| El asiento falla o demora | El documento vale y dice «Todavía sin asiento». Aparece en el control contable (ADR-091), y cerrar el mes lo exige resuelto |

La aprobación, la firma extra y la anulación son **una sola por documento**, con índice único.

### El asiento: lo que puede salir mal

| Caso | Qué pasa |
| --- | --- |
| Un pago anulado como «Nunca salió» espera confirmación | **Sigue contando como pagado** hasta que la segunda persona confirme. Mientras tanto no se puede volver a pagar |
| El libro rechaza el hecho porque falta una cuenta | Queda en la cola de fallidos. Se reprocesa el mismo hecho, con la misma clave: no duplica |
| La anulación llega antes que su original | Espera en el libro. Pasado un plazo configurable, aparece en el control contable como pendiente |
| Documentos anteriores al motor | Se ven como «Anterior a la contabilidad automática», no como un error. Contabilidad decide si se asientan o entran como saldo inicial |

**Fuera de esta entrega:** notas de crédito y anulaciones parciales. Se anula por el total.

## Motivo

- **Regla 98.7, una por una.** Ciclo de vida propio: ya lo tienen los servicios que existen. Despliegue o escala distintos: no hay
  evidencia. Riesgo distinto: el dinero sigue en `nucleo-financiero`; `erp` registra y no transfiere. Frontera de equipo: no existe.
- El estado derivado conserva quién hizo cada paso y no pide permiso de `UPDATE` sobre documentos con dinero.
- Si `erp` eligiera cuentas habría dos lugares con reglas contables, y se desalinearían.

## Alternativas descartadas

- **Servicio `comercial` o `crm`:** no cumple ningún criterio de la regla 98.7.
- **Otra aplicación web:** segundo ingreso y segunda superficie de permisos. Es una pregunta abierta al usuario; esta es la recomendación.
- **Permitir `UPDATE` en las facturas** para aprobar o enlazar: rompe la regla 91.1.3.
- **Copiar el libro en `erp`:** dos fuentes para el mismo número (regla 91.1.5).
- **Llamar al libro dentro de la transacción del documento:** una caída del libro impediría trabajar, y la regla 98.3 lo prohíbe.

## Consecuencias

- `erp` pasa a consumir eventos. Necesita su oyente, la lectura desde el principio la primera vez y su cola de fallidos.
- Faltan columnas para saber quién cargó una orden y una factura. Las filas viejas no lo tienen: una factura vieja sin aprobar no se
  aprueba, se anula y se vuelve a cargar.
- Entre el documento y su asiento hay una demora. La pantalla la muestra.
- **Límite declarado:** `erp` no guarda la cuenta bancaria del proveedor. Quien paga la toma del banco, y el sistema no detecta un
  cambio de cuenta. Cuando se agregue, el cambio lo confirma otra persona y con espera.
- El pago sigue siendo el registro de una transferencia hecha en el banco. Comprobarla contra el extracto llega con «Bancos».
- El menú tenía un tope de seis entradas (2026-10-26). Se acuerda el cambio con su dueña.

## Cómo se verifica

Pruebas de `erp` con el rol `svc_erp` para cada fila de la tabla, con dos operaciones simultáneas donde corresponde; pacto del hecho y
del aviso con `nucleo-financiero` en los tres niveles; y un recorrido real con tres personas donde el libro cuadre.

## Ver también

[[ADR-057 Poder de compra · dónde vive el comercio aliado]] · [[13_contabilidad_erp]] · [[CU-103 Registrar y pagar una factura de proveedor]]
