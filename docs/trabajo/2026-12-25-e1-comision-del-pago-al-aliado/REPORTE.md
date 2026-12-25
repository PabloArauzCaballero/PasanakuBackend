> **AVANCE: 14 / 14 — 100,0 %.**

# Reporte — Lo que tarifas rechazaba: el negocio cobra su venta y la cuota emite su QR

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h5`
- Peldaño de evidencia alcanzado: `TESTED`. Cada consumidor se probó contra la `tarifas` real, como proceso aparte. E4 y T2 recorrieron la compra con servicios reales sobre `b029a5846`, un commit anterior a la corrección de R1.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | `nucleo-financiero` cotiza con un UUID derivado de la retención; el reintento manda el mismo | `:servicios:nucleo-financiero:integrationTest --tests '*CU13PactoTarifas*'` | PASS · `evidencia/pruebas.txt` |
| H1.S1.M2 | `tarifas` admite a `SERVICIO_PUBLICIDAD` solo para cotizar `COMPRA_A_ALIADO` | `:servicios:tarifas:webTest --tests '*CotizarComisionDeNucleoPacto*'` | PASS · `evidencia/pruebas.txt` |
| H1.S1.M3 | La aplicación `tarifas` entera, con `svc_tarifas`, responde lo que el pacto promete | `:servicios:tarifas:integrationTest --tests '*CU30CompraAAliadoRolReal*'` | PASS · `evidencia/pruebas.txt` |
| H1.S1.M4 | Contra la `tarifas` real, una compra trabada se completa con un solo asiento aunque la repitan ocho a la vez | `:servicios:nucleo-financiero:integrationTest --tests '*CU13ContraTarifasReal*'` | PASS · `evidencia/pruebas.txt` |
| H1.S1.M5 | Con una tarifa cargada, `nucleo-financiero` puede leer el precio. Antes solo andaba lo gratuito | `:servicios:nucleo-financiero:integrationTest --tests '*CU13*Tarifas*'` | FAIL antes, PASS después · `evidencia/pruebas.txt` |
| H1.S2.M1 | Fallo reproducido: con `aportes` y `tarifas` reales no se podía emitir ninguna orden de cobro de cuota | `:servicios:aportes:integrationTest --tests '*CU21ContraTarifasReal*'` | FAIL antes del arreglo · `evidencia/pruebas.txt` |
| H1.S2.M2 | La orden se emite con su comisión; repetirla o tocar seis veces a la vez da la misma orden y una sola cotización | idem | PASS · `evidencia/pruebas.txt` |
| H1.S2.M3 | La cotización es de la cuenta que la pide: la de otra, con la misma referencia y clave, no cambia ni traba la comisión (R-TAR-23) | `--tests '*ContraTarifasReal*' --tests '*CU30*'` | PASS · `evidencia/pruebas.txt` |
| H1.S2.M5 | Nadie acepta la cotización de otra cuenta. Las semillas de dev y de volumen se siembran dos veces en una base nueva y la segunda no inserta nada | `--tests '*CU30CotizacionAjena*'`, `sembrar_dev.sql`, `sembrar_volumen.sql` | PASS · `evidencia/pruebas.txt` |
| H1.S2.M4 | Una cotización vencida sin orden emitida no traba esa clave | `--tests '*CU21CotizacionVencida*'` | PASS · `evidencia/pruebas.txt` |
| H1.S3.M2 | PR #991 abierto; R1 encontró un P1 y un P2, corregidos | — | Falta su nueva revisión |
| H1.S3.M3 | Recorrido real de E4, con identidad, publicidad, nucleo, tarifas y conversaciones: compra de 45,00 = 43,50 del comercio + 1,50 de comisión; con `tarifas` apagado, se paga sola al volver; una en `PAGO_FALLIDO` se paga sola con el trabajo de E3 | Informe de E4 a esta sesión | PASS sobre `b029a5846` |
| H1.S3.M4 | P1 de T2: después de un reinicio, `tarifas` tomaba el reintento de un cobro por otro pedido y el negocio no cobraba hasta 24 horas. El cuerpo sale ahora siempre con los mismos bytes | `:servicios:nucleo-financiero:integrationTest --tests '*CU13ContraTarifasReal*'` | FAIL antes, PASS después · `evidencia/reinicio.txt` |
| H1.S3.M1 | Sin regresiones en los tres servicios | `check`, `integrationTest`, cobertura y `scripts/verificar_*.py` | PASS · `evidencia/pruebas.txt` |

## A medias
ninguna

## Pendiente
ninguna microtarea. La fusión es de F1, después de la aprobación de R1.

## Dinero (regla 91.6)
La orden de cobro no mueve dinero: fija cuánto se cobra. Cuota 500,00 + comisión 12,50 = QR de 512,50. El asiento es el del pago al aliado.

| Punto | Dónde se ve |
|---|---|
| Asiento | Compra de 120,00 con comisión 6,00: debe 120,00 a la persona; haber 114,00 al aliado y 6,00 a ingresos |
| Idempotencia | Un rechazo y dos pagos sobre la misma retención dejan un asiento; las dos cotizaciones usan la misma clave |
| Cuadre | `debe=120.00 haber=120.00` |
| Reversa | No cambia: es la de `CU13PagoAlAliadoTest`, sigue en verde |
| Redondeo | No cambia: HALF_EVEN a dos decimales; el residuo queda del lado del aliado |

## Seguridad (regla 90.6)
| Punto | Respuesta |
|---|---|
| Amenaza | Que la excepción para un servicio le abra algo a una persona, o al servicio algo más que esta cotización |
| Control | `ComisionesController.cotizarComision` y `exigirAlcanceDelServicio` |
| Prueba | 403 para seis hechos distintos, tres rutas de comisiones, dos servicios y tres roles sin el permiso; y que ninguna otra ruta de `tarifas` nombra a ese servicio |
| Amenaza 2 (R1) | Que otra cuenta cotice antes, por Bs 1, con la misma referencia y una clave que se puede calcular, y la operación legítima use ese precio |
| Control 2 | La cotización se busca por cuenta, referencia y clave; la unicidad vive en `uq_cotizacion_idem_por_cuenta`; la misma cuenta con otro importe, hecho o tarifario recibe 409; `nucleo-financiero` y `aportes` comprueban `montoBase` |
| Prueba 2 | `CU13ContraTarifasReal`, `CU21ContraTarifasReal`, `CU30CompraAAliadoRolReal`, `CU30Test` |
| Riesgo residual | Quien tenga el token de `publicidad` puede saber la comisión de una compra: es un precio, no un dato de una persona |

## Qué pasa con las compras ya trabadas
No se perdió nada: el saldo de la persona sigue retenido y marcado, sin vencer. Con este arreglo, repetir el pago lo completa una sola vez. **Quién repite:** el trabajo programado de E3 en `publicidad` (`ReintentoDePagos`), que no está en este PR. Mientras no entre, la compra se destraba si el negocio vuelve a confirmar la entrega.

## Evidencia
`evidencia/pruebas.txt`. Artifact de capturas: ninguno, sin cambio visual.

## No cubierto
- Los servicios corriendo juntos con el commit final: E4 recorrió el anterior. T2 pagó tres cuotas de punta a punta, sin comisión. La identidad de las pruebas contra `tarifas` real es un doble: los tokens los firma la prueba.
- El pago del QR de la cuota por un proveedor real.
- El servidor de TEST: no se tocó.

## Desvíos del plan
- Se sumó la orden de cobro de `aportes` (H1.S2): el mismo defecto, hallado por T2, asignado por la orquestadora.
- Una corrida de regresión se trabó (nueve hilos esperando el candado del registro, sin dueño visible) y se repitió completa. No volvió a pasar; no encontré la causa.
- La orquestadora pidió que las compras trabadas se completen solas. Eso vive en `publicidad`, ajena a esta sesión: lo hace E3 con el diseño que le pasé.

## Riesgos residuales
- Otros cuatro clientes con clave arman el cuerpo en un orden que cambia con cada arranque (los buscó R1): `LibroPorHttp` de inversiones, `BilleteraPorHttp` y `AccesosDeIdentidadPorHttp` de publicidad y `TokensDeInvitacionPorHttp` de grupos. Hoy no fallan, porque `nucleo-financiero` e `identidad` no comparan el cuerpo. Hay que ordenarlos antes de encender esa comparación ahí: va en un PR aparte.
- Las respuestas que `tarifas` guardó antes de este arreglo pueden seguir contestando 409 hasta que venzan sus 24 horas.
- **Nombres que no coinciden** (lo halló T2): `nucleo-financiero` cotiza `RETIRO_ACREDITADO` y `RECARGA`; el catálogo de `tarifas` tiene `RETIRO_EJECUTADO` y `RECARGA_ACREDITADA`, y `COMPRA_A_ALIADO` no existe ahí. Hoy es gratuito y no se pierde nada, pero cuando se les ponga precio no se cobraría, porque «sin concepto» se lee como gratis. Queda para el PR siguiente.
- Una compra cuya comisión resultó inválida (AP-CU13-06, por una tarifa mal cargada) no se retoma sola al corregir la tarifa: a decidir con E3.
- Si `tarifas` se cae justo después de cotizar y antes de guardar su respuesta, esa clave queda «en proceso» hasta 24 horas y ese pago espera. No se paga dos veces ni se pierde: sale en un reintento posterior.

## Decisiones y ambigüedades
- La clave de la orden de cobro cambia cada 10 minutos: menos que los 15 que vale una cotización. Una orden ya emitida no se ve afectada.
- Las cotizaciones anteriores al cambio quedan sin cuenta y no se devuelven a nadie: vencen a los 15 minutos.
- El esquema va antes que el código. El código anterior sigue andando con las columnas nuevas vacías.
- `TarifasReal` está en `nucleo-financiero` y en `aportes`: ponerla en `comun-pruebas` la dejaba sin prueba propia y bajaba su cobertura. Sigue el precedente de `GruposReal` en `garantia`.
- Las órdenes ya emitidas no se tocan: el reintento devuelve la orden guardada antes de cotizar.
- La clave se deriva del id y no se guarda: el id de la retención ya es único y estable.
