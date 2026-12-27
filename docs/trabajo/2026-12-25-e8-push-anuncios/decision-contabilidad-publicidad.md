# Para Contabilidad: cómo registrar la publicidad que vendemos

Hoy se puede facturar y cobrar publicidad, pero **ningún cobro llega a la contabilidad**. Para conectarlo necesitamos seis
respuestas. Hasta tenerlas, todo queda apagado y no se registra nada.

Los códigos salen del plan de cuentas cargado en el sistema. Los importes son un ejemplo inventado, **sin impuestos**: una
factura de Bs 125,50 y una corrección de Bs 25,50.

## 1. ¿Cuándo se reconoce el ingreso?

| Momento | Opción A: al facturar | Opción B: al cobrar |
| --- | --- | --- |
| Se emite la factura | Debe 1.2.03 Por cobrar, publicidad: 125,50 · Haber 4.2.01 Ingresos por publicidad: 125,50 | Sin asiento |
| Se cobra | Debe *cuenta donde entra la plata*: 125,50 · Haber 1.2.03: 125,50 | Debe *cuenta donde entra la plata*: 125,50 · Haber 4.2.01: 125,50 |
| Se corrige y **no** estaba pagada | Debe 4.2.01: 25,50 · Haber 1.2.03: 25,50 | Sin asiento |
| Se corrige y **ya** estaba pagada | Debe 4.2.01: 25,50 · Haber *saldo a favor*: 25,50 | Debe 4.2.01: 25,50 · Haber *saldo a favor*: 25,50 |
| Ese saldo se usa en la factura siguiente | Debe *saldo a favor*: 25,50 · Haber 1.2.03: 25,50 | Debe *saldo a favor*: 25,50 · Haber 4.2.01: 25,50 |

Con la opción A se ve en la contabilidad lo que nos deben. Con la B, solo aparece cuando entra la plata.

La documentación del sistema (CU-104) habla hoy de la opción B, pero nadie de Contabilidad la confirmó.

## 2. ¿En qué cuenta entra la plata?

Un cobro puede ser en efectivo, QR, tarjeta o transferencia. El plan tiene 1.1.01 (custodia), 1.1.02 (bancos recaudadores)
y 1.1.03 (efectivo en puntos de atención). **No encontramos una cuenta para el banco propio de la empresa.** La 1.1.01 es
dinero de los usuarios: este ingreso no debería mezclarse ahí.

| Forma de cobro | Cuenta |
| --- | --- |
| Efectivo | |
| QR | |
| Tarjeta | |
| Transferencia | |

## 3. ¿Qué cuenta usa el saldo a favor de un anunciante?

No existe. Es una deuda nuestra con el anunciante, así que sería un pasivo. La más parecida, 2.3.02, es la que usamos para
pagarles a los socios comerciales.

## 4. ¿La corrección resta del ingreso o va aparte?

La tabla resta de 4.2.01. La alternativa es 5.2.02, Devoluciones y bonificaciones a clientes.

## 5. ¿Cómo se separan los impuestos?

El plan tiene 2.2.01 (IVA débito fiscal) y 2.2.02 (IT). Necesitamos saber si el importe facturado ya los incluye, en qué
momento se registran y cómo se ajustan al corregir. El sistema no los calcula para publicidad.

## 6. ¿Cuántos días tiene el anunciante para pagar?

Sin este plazo no se puede abrir la cuenta por cobrar de cada factura.
