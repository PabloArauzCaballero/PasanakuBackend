# Propuesta — ERP comercial de AportaYa

**En una frase:** el mismo backoffice, con una parte comercial y financiera donde cada área entra directo a su trabajo y
cada papel deja su asiento sin que nadie lo escriba.

**Sin servicio ni aplicación nuevos.** `erp` ya es dueño de compras, cobranza, presupuesto, activos y cierre; `publicidad`, de
negocios y campañas; `nucleo-financiero`, del libro. Ninguna razón de la regla 98.7 pide otro servicio. Queda en el ADR-096.

## Qué ve cada área

| Entrada del menú | Para quién | Qué responde |
| --- | --- | --- |
| Clientes y ventas | Comercial | ¿A qué negocio llamo hoy y cómo voy con mi meta? |
| Facturar y cobrar | Cobranza, Tesorería | ¿Quién nos debe, cuánto y desde cuándo? |
| Comprar y pagar | Compras, Contabilidad, Tesorería | ¿Qué falta aprobar y qué hay que pagar esta semana? |
| Presupuesto | Jefes de área, Contabilidad | ¿Cuánto me queda? |
| Bancos | Tesorería | ¿Cuánta plata tiene la empresa y coincide con el banco? |
| Activos | Contabilidad | ¿Qué tenemos y cuánto vale? |
| Cierre y reportes | Contabilidad, Auditoría | ¿Está todo para cerrar? ¿Ganamos o perdimos? |
| Marketing | Marketing | ¿Cuánto costó cada campaña y qué trajo? |

Cada persona ve solo las entradas de su rol. La pantalla de entrada muestra sus pendientes. Las palabras son «por pagar»,
«vencida», «falta aprobar»; debe y haber aparecen solo en Contabilidad. Los roles y permisos los define E13, los tableros E16.

## Entregas, por valor

| # | Entrega | Al terminar, alguien puede… | Depende de |
| --- | --- | --- | --- |
| 1 | **Comprar y pagar** | Cargar un proveedor, pedir, registrar la factura; otra persona la aprueba y una tercera la paga, con número de operación. Anular con contra-asiento. Corrige los problemas 2 a 6 y estrena el asiento automático | E15, E13 |
| 2 | **Facturar y cobrar** | Ver a cada cliente con lo que debe, sus vencidos por antigüedad y su estado de cuenta descargable. Cobrar, emitir nota de crédito y dar por perdida una deuda con dos personas | E8, E15; preguntas 2 y 3 |
| 3 | **Clientes y ventas** | Seguir un negocio desde el primer contacto hasta su alta, contrato y paquete, con tareas y metas | E7; pregunta 4 |
| 4 | **Bancos** | Ver la plata propia de la empresa, cargar el extracto y unir cada línea con su pago o cobro | Pregunta 5 |
| 5 | **Presupuesto contra real** | Armar el presupuesto por área, que otro lo apruebe, y ver el gasto donde corresponde | Entrega 1 |
| 6 | **Cierre y reportes** | Revisar una lista de control antes de cerrar y bajar balance, resultados, mayor y sumas y saldos. Alta y baja de activos | E11, E15 |
| 7 | **Marketing** | Ver el costo de cada campaña contra lo que trajo | Entregas 1 y 5, E8, E16 |

La 1 va primera porque no espera ninguna respuesta del usuario para construirse, arregla algo que hoy no funciona y prueba con
E15 el mecanismo que usan todas las demás.

## Cómo se une cada papel con su asiento

1. El ERP avisa **el hecho** por su bandeja de salida, en la misma transacción que guarda el documento: qué pasó, qué documento,
   importes separados por concepto, moneda, fecha y área. No elige cuentas.
2. El motor de E15 decide las cuentas, comprueba que cuadre y registra una sola vez por hecho.
3. Del asiento al documento: `origen_tipo` y `origen_id`, que ya existen.
4. Del documento al asiento: el libro avisa que registró y el ERP lo anota en una tabla de enlaces a la que solo se agrega. Las
   facturas y los cobros no admiten cambios, así que su columna `asiento_contable_id` no se puede completar después.
5. Anular crea un documento de anulación, y ese hecho genera el contra-asiento. Nada se edita.
6. Si falta el asiento, el documento dice «Todavía sin asiento» y aparece en el control de E11.

**Provisorio:** toda regla que dependa de Contabilidad se marca así en pantalla, y en producción no arranca hasta su confirmación.

## Preguntas para el usuario

1. **¿Lo querés dentro del mismo backoffice o en una dirección aparte?** Recomiendo el mismo: un solo ingreso, los mismos
   permisos, y cada persona ve solo lo suyo.
2. **¿La venta de publicidad cuenta como ingreso al facturar o recién al cobrar?** Recomiendo al facturar: así se ve lo que nos
   deben. Lo tiene que confirmar tu contador, igual que el IVA y el IT.
3. **¿Cuántos días tiene un cliente para pagar?** Recomiendo 30, con la posibilidad de cambiarlo en cada contrato.
4. **¿Qué le cobramos al negocio, además de la publicidad?** Hoy los paquetes no tienen precio. Recomiendo una cuota mensual por
   paquete, con el precio cargado por una persona y aprobado por otra. Sin precio cargado, no se factura.
5. **¿La empresa tiene una cuenta bancaria propia, separada de la que guarda la plata de los usuarios?** Recomiendo que sí y que
   el ERP use solo esa. Alcanza con decirnos el banco; el número no va en este chat.
6. **¿A partir de qué monto una compra necesita además tu aprobación?** Recomiendo personas distintas para cargar, aprobar y
   pagar en toda compra, y una firma extra por encima de un tope que fijes vos. Hasta tenerlo, la firma extra se pide siempre.
7. **¿Las facturas salen ya con validez ante Impuestos?** Recomiendo empezar con un documento interno que diga claramente que no
   es factura fiscal, y bloquear la emisión en producción hasta tener la autorización.
