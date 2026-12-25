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
> usuarios por función y registros contables automáticos. **Propuesta**: falta la revisión de R6 y R1 y el acuerdo con E15 sobre
> el contrato del asiento (decisión 3).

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
3. **`erp` informa el hecho; el libro decide el asiento.** El hecho sale por *outbox* en la transacción del documento. El motor es
   de E15 (ADR-097). `erp` guarda el enlace al recibir el aviso de registrado, deduplicado por mensaje y único por documento y hecho.
4. **Personas distintas, comprobado contra la persona.** Quien carga no aprueba, quien aprueba no paga y quien carga no paga. Se
   compara el sujeto del token con el de los pasos anteriores, aunque alguien reúna dos roles; un *trigger* lo repite en la base.
   Los permisos los define E13.
5. **Importe con su moneda.** Un pago va en la moneda de su factura, y una factura, en la de su orden. Nunca se suman monedas
   distintas. En compras no hay reparto ni redondeo: los importes entran con dos decimales y se restan exactos.
6. **Lo que depende de Contabilidad es configurable y se marca provisorio.** En producción no arranca sin su confirmación.

### Comprar y pagar: casos que la base tiene que sostener

| Caso | Qué pasa |
| --- | --- |
| Dos pagos a la vez por el total | La factura se bloquea al leerla: entra uno; el otro recibe el rechazo por saldo |
| Reintento con la misma clave | Devuelve el mismo pago |
| Otra clave, mismo número de operación bancaria | Rechazado: el número es único por banco de origen, forma de pago y moneda |
| La misma factura del proveedor cargada dos veces | Rechazada por `uq_factura_proveedor_numero` |
| Se anuló y hay que cargarla bien con el mismo número | Se admite como corrección, con número correlativo y solo si la anterior está anulada |
| Varias facturas contra una orden | La orden se bloquea y se compara la suma de las no anuladas |
| Anular una factura sin pagos | Una sola vez, con motivo y por otra persona que quien la cargó. Genera contra-asiento |
| Anular una factura con pagos | Rechazado: primero se anula cada pago, que exige que el dinero haya vuelto o que el pago no haya salido |
| El período del documento está cerrado | El contra-asiento va con la fecha de hoy, en el período abierto, y cita al original |
| El asiento falla o demora | El documento vale y dice «Todavía sin asiento». Aparece en el control contable (ADR-091), y cerrar el mes lo exige resuelto |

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
- El pago sigue siendo el registro de una transferencia hecha en el banco. Comprobarla contra el extracto llega con «Bancos».
- El menú tenía un tope de seis entradas (2026-10-26). Se acuerda el cambio con su dueña.

## Cómo se verifica

Pruebas de `erp` con el rol `svc_erp` para cada fila de la tabla, con dos operaciones simultáneas donde corresponde; pacto del hecho y
del aviso con `nucleo-financiero` en los tres niveles; y un recorrido real con tres personas donde el libro cuadre.

## Ver también

[[ADR-057 Poder de compra · dónde vive el comercio aliado]] · [[13_contabilidad_erp]] · [[CU-103 Registrar y pagar una factura de proveedor]]
