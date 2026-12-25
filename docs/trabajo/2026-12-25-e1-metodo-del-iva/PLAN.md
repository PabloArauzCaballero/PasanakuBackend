# Plan — El IVA se calcula con la regla del día de la factura

- Fecha: 2026-12-25 · Servicio: `tarifas` · Predecesor: condición 146 (`…-h28`) · Origen: condición 155 (PRODUCCIÓN)
- Resultado observable: de una comisión de Bs 10,50 la factura declara el IVA que corresponde a su fecha, y publicidad y el ERP usan la misma cuenta.
- Kill-test: dos facturas a los dos lados de un cambio de método con el mismo IVA, o una nota de crédito con el método nuevo.

## Hallazgos
- El cálculo saca 13/113 del precio (10,50 → 1,21) e ignora `impuesto.tipo_calculo`. Hoy el IVA boliviano es «por dentro»: 13 % del total (10,50 → 1,37).
- La Ley 1733 (27/05/2026) lo pasa a «por fuera» desde el mes siguiente a su decreto. No encontré publicado ese decreto (última fuente: 22/11/2026).
- El IVA de la factura llegaba escrito en el pedido: nadie comprobaba que fuera el correcto.
- El seeder de impuestos usa la fecha del día como parte de la clave: correrlo otro día carga una segunda versión vigente, y el impuesto se contaría dos veces.
- Hoy no se cobra ninguna comisión: nada de esto movió plata.

## Fuentes
Secundarias; el texto oficial lo confirma Contabilidad.
- Método actual, 14,94 % efectivo: [KPMG, guía de impuestos indirectos](https://assets.kpmg.com/content/dam/kpmg/es/pdf/2016/11/indirect-tax-guide-bolivia-2016.pdf) y [SIN, RA 05-1157-96](https://www.impuestos.gob.bo/wp-content/uploads/2025/10/RA05-1157-96.pdf).
- Ley 1733 y su vigencia: [boliviaimpuestos.com](https://boliviaimpuestos.com/iva-por-fuera-ley-1733/) y [El Mundo](https://elmundo.com.bo/iva-transparente-en-bolivia-como-funciona-y-que-cambiara-en-las-facturas/).
- Redondeo: [RND 102500000013](https://boliviaimpuestos.com/rnd-n-102500000013-tratamiento-de-decimales/), tercer decimal en 5 o más sube. Vale para declaraciones; para facturas no encontré la norma.

## Diseño
1. `ImpuestosDelImporte`: una sola cuenta con los dos métodos. El neto es lo que queda del total, así ningún centavo se pierde.
2. Cuál método rige es un dato con vigencia (`tipo_calculo`), no código. No se carga ninguna fila «por fuera».
3. La factura calcula su IVA en el servidor, con la fecha en que nació la comisión, en hora de Bolivia. Si viene informado y no coincide, se rechaza.
4. `GET /facturas/impuestos` para quien factura otra cosa. En una nota de crédito se manda la fecha de la factura original.

## Alcance
- IN: `tarifas` y su contrato. OUT: el valor sembrado, publicidad (E8), ERP (E14).
- Ambigüedades, para Contabilidad: si el decreto ya salió; si la base del IT (3 %) es el total facturado; el método de hoy, antes de cobrar la primera comisión.

## H1 — Una sola cuenta de impuestos
**CA:** Dada una factura, cuando se emite, entonces su IVA es el de su fecha. **DoD:** los de abajo. **Estado:** HECHO

### H1.S1 — Los cambios
**CA:** neto más impuestos siempre es el total. **DoD:** los de abajo. **Estado:** HECHO
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | La cuenta | 10,50 da 1,37 por dentro y 1,21 por fuera; suma en 5.001 importes | `*ImpuestosDelImporte*` | HECHO |
| H1.S1.M2 | La factura | Correcta a los dos lados del cambio; un IVA ajeno se rechaza | `*CU32MetodoDelIva*` | HECHO |
| H1.S1.M3 | La consulta | Contabilidad y publicidad la leen; una persona, 403 | `*FacturasController*` | HECHO |
| H1.S1.M5 | Lo que deshacía un despliegue (P1 de R1 en #1139) | Dos despliegues en días distintos no cambian el método; dos versiones que se pisan no entran | base real, `*CU32MetodoDelIva*` | HECHO |
| H1.S1.M6 | La misma base al sumar y al sacar; sin IVA no se cotiza (P2 de R1) | Ida y vuelta con dos impuestos, a un centavo | `*ImpuestosDelImporte*` | HECHO |
| H1.S1.M4 | Regresión | 0 fallas | cinco corredores y `testBarrido` | HECHO |
