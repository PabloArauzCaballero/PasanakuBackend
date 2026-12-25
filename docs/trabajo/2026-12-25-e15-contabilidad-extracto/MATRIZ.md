# Matriz de cobertura contable (E15, 2026-12-25)

Base: `dev` + #991 + #976 + #1006 + #1007 + libro de E11. Plan de cuentas: el que se siembra. Cómo se comprobó:
**E** = ejecutado contra PostgreSQL · **L** = leído en el código, sin ejecutar. Salida en `evidencia/matriz.txt`.

## 1. Hechos con asiento que cuadra

| Hecho | Lo genera | Asiento | |
|---|---|---|---|
| Recarga | nucleo, CU-10 | D 1.1.01 / H 2.1.01 | E |
| Retiro y su costo | nucleo, CU-11 | D 2.1.01 / H 1.1.01 / H 4.1.01 | E |
| Pago por QR a un negocio | nucleo, CU-12 | D 2.1.01 / H 2.3.02 | E |
| Recargo por mora cobrado con saldo | nucleo, por evento de aportes | D 2.1.01 / H 2.1.03 | E |
| Cuota con saldo o por QR | nucleo, por evento de aportes | D 2.1.01 o 1.1.01 / H 2.1.02 | L |
| Entrega sin deducciones, o que repone el fondo | entregas → nucleo | D 2.1.02 / H 1.1.01 (/ H 2.1.03) | E |
| Devolución del fondo | garantia → nucleo | D 2.1.03 / H 2.1.01 | E |
| Reembolso de cuota pagada con saldo | aportes → nucleo | inverso del original | L |
| Reverso de una operación con asiento | nucleo, CU-14 | contra-asiento enlazado | L |

## 2. Huecos: plata que se mueve sin asiento, o asiento que no entra

| # | Hecho | Qué pasa hoy | |
|---|---|---|---|
| 1 | **Comisión devengada** | `tarifas` manda la cuenta `4.1`, un título. La base la rechaza (R-CTB-02): **ninguna comisión devengada entra al mayor**. El mapeo se había corregido, pero manda el código que viaja en el evento | E |
| 2 | **Devolución de comisión** | Exige el asiento del punto 1: queda reintentando | L |
| 3 | **Comisión cobrada e incobrable** | Nadie consume el evento: arreglado el 1, la cuenta por cobrar 1.2.01 crecería sin bajar nunca | L |
| 4 | **Compra en la tienda y retiro del negocio** | El código existe, pero `CONSUMO_DE_SOCIOS_HABILITADO` viene en `false` en `docker-compose.coolify.yml`. Falta mirar el valor real de TEST | L |
| 5 | **Transferencia entre personas y a un grupo** | Sin asiento. Hacia un grupo, además, 2.1.01 queda de más y 2.1.02 de menos | L; E11 lo ejecutó |
| 6 | **Inversión y rescate** | Sin asiento y sin cuenta en el plan | L; E11 lo ejecutó |
| 7 | **Reembolso de cuota pagada por QR** | Se descarta (`CANAL_SIN_BILLETERA`). `aportes` lo da por EJECUTADO, pero nadie devuelve la plata: queda en la billetera del grupo | L |
| 8 | **Publicidad facturada y cobrada** | Ningún consumidor | L |
| 9 | **Factura y pago a proveedor, cuenta por cobrar y su cobro, depreciación** | Eventos sin consumidor y sin asiento propuesto | L |
| 10 | **Entrega con deducción** (7 tipos sin cuenta) | Se rechaza la entrega ENTERA, no solo la deducción. Hoy el código solo escribe la de reposición, que sí entra | E |
| 11 | **Costo que cobra el proveedor de pagos** | La recarga se asienta por lo acreditado; no hay asiento del costo (5.1.01) | L |
| 12 | **Ajuste por diferencia de custodia** | Se detecta, pero no hay forma de asentarlo | L |
| 13 | **Operaciones en dólares** | El plan solo tiene cuentas en bolivianos: se rechazan | L |

Retener y liberar saldo no lleva asiento: la plata sigue siendo de la persona. Se informa como saldo retenido.

Cobertura, deuda abonada, recargo del fondo y castigo: su asiento entra y cuadra (E), pero **ningún código de producción los llama** (L): hoy esos hechos no ocurren solos.

## 3. Problemas de fondo del mayor

| # | Problema | |
|---|---|---|
| A | **Los períodos cerrados no se respetan.** Todo asiento automático nace sin período y la base lo acepta con fecha dentro de uno cerrado | E |
| B | **La línea no dice de quién es la plata.** El auxiliar por persona es `movimiento_billetera`, y nada comprueba cada día que su suma sea la de 2.1.01 | E (esquema) |
| C | **No hay fecha valor**, solo la de registro | E (esquema) |
| D | **La entrega baja el mayor, pero no la billetera del grupo.** Consecuencia, reproducida: cuota de 500, entrega de 500 y un reembolso de 200 que se paga con plata que ya salió | E |
| E | **El cierre y el balance suman por período**, y todo asiento automático nace sin él: hoy no suman ninguno | L |

## 4. Extracto actual (CU-15), leído

- No trae los movimientos: solo saldo final, cantidad y un sello. El sello es un hash sin clave: cualquiera puede fabricarlo.
- Corta el día con la zona horaria de la base, no con la de La Paz.
- Depende del cierre del día pedido, que se lanza a mano y guarda el saldo del momento en que se corre, no el de la medianoche.
- Resta las retenciones de hoy a un saldo de una fecha pasada.

## 5. Dudas para Contabilidad o el usuario

Lo provisorio se implementa y queda frenado en producción por `CUENTAS_LOGICAS_APTO_PRODUCCION`.

| # | Pregunta | Quién | Recomendación |
|---|---|---|---|
| D1 | ¿Qué cuenta representa la plata invertida? | Contabilidad | Nueva, de pasivo: `2.1.05 Dinero de usuarios en inversión`. La ganancia sigue sin asiento hasta definir de dónde sale |
| D2 | ¿Qué cuenta es el banco **propio** de la empresa? El plan no la tiene | Contabilidad | Nueva: `1.1.04 Bancos — recursos propios`. Gastos y cobros de la empresa nunca pasan por la custodia (1.1.01) |
| D3 | ¿Cuándo se cobra la comisión ya devengada? | Contabilidad | Al cobrarla: D 1.1.01 o 2.1.01 / H 1.2.01. El traspaso de la custodia al banco propio, en un asiento aparte y aprobado |
| D4 | ¿Cuándo es ingreso la publicidad, y dónde va el saldo a favor? | Contabilidad | Al facturar el mes: D 1.2.03 / H 4.2.01. Saldo a favor: nueva `2.3.03 Anticipos de clientes`. El impuesto, sin definir |
| D5 | ¿Cómo se separa el IVA de una compra? | Contabilidad | Asentar el total en 5.3.02 / 2.3.01, sin crédito fiscal, hasta tener la regla |
| D6 | ¿Quién paga el costo del proveedor de pagos? | Usuario | La empresa: D 5.1.01 / H 1.1.04 |
| D7 | ¿Una comisión incobrable es pérdida? | Contabilidad | D 5.2.01 / H 1.2.01, con aprobación de dos personas |
| D8 | ¿Qué cuenta lleva cada deducción de la entrega? | Contabilidad | No inventarlas; ninguna se genera hoy salvo la reposición |
| D9 | ¿Se opera en dólares? | Usuario | No hasta tener cuentas en dólares |
| D10 | Hecho de un mes ya cerrado que llega tarde | Contabilidad | Asentarlo en el período abierto, con la fecha valor original |

No hace falta esperar respuesta para los puntos 1, 2, 4, 5, 7, A, B, C y D: tienen una sola lectura correcta.
