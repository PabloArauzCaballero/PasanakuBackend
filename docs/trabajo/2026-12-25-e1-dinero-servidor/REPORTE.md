> **AVANCE: 32 / 38 — 84,2 %.** Este reporte cubre el PR 1 (retiro, pago por QR y libro de asientos) y el PR 2 (confirmación por acto).

# Reporte — E1: dinero en el servidor

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Ramas: `…-h2` (PR 1) y `…-h3` (PR 2), sobre `dev`
- Peldaño de evidencia: `TESTED`. Se probó por HTTP y con el rol real, contra la `tarifas` real como proceso aparte y dobles de los demás vecinos. T2 recorrió una versión anterior con los 17 servicios juntos; falta repetirlo sobre esta.

## Completado
Comando de cada fila: `./gradlew :servicios:<servicio>:<tarea> --tests '<clase>'`. Salida: `evidencia/regresion-1.txt` y `evidencia/regresion-2.txt`.

| ID | Qué se logró | Prueba | Resultado |
|---|---|---|---|
| H1.S1 | Contratos `nucleo-financiero` 3.0.0 y `entregas` 5.2.0, publicados y avisados a E2 | compila la interfaz generada | PASS |
| H2.S1 | El retiro va solo a la cuenta de cobro propia, verificada, en la misma moneda y pasado su enfriamiento. En TEST se valida el segundo factor real | `CU11RetiroRechazado`, `CU18MiCuentaConRolReal`, `ArranqueSimulaciones` | PASS |
| H2.S2 | Un trabajo programado despacha cada retiro y lo termina. Sin proveedor habilitado se rechaza **antes** de retener. La persona ve sus retiros | `CU11DespachoDeRetiros`, `CU11RetiroDePuntaAPunta`, `MisRetirosWeb` | PASS |
| H2.S3 | Asiento de partida doble del retiro y su reversa | `CU11RetiroDePuntaAPunta` | PASS |
| H3.S1 | Desembolso simulado solo en perfiles de prueba y con flag. Con el flag en otro perfil, el servicio no arranca | `ArranqueSimulaciones`, `PagosDePruebaControllerWeb` | PASS |
| H4.S1 | Pagar por QR a un negocio verificado, al instante, con asiento e idempotencia; siempre con segundo factor, también entre personas | `CU12PagoANegocioPorQr`, `CU12PagoPorQrRechazado`, `CU12SegundoFactorDelPago` | PASS |
| H5.S1 | Libro de asientos para operadores: por operación, fecha y cuenta, paginado, con rastro de lectura | `CU24LibroDeAsientos`, `LibroDeAsientosWeb` | PASS |
| H6.S1.M1 | Regresión después de la revisión: `nucleo-financiero` 860 de integración, 161 unitarias, 179 web y 4 de barrido, sin fallas (`evidencia/regresion-3.txt`); `entregas` 265 de integración y 117 web; cobertura sobre el mínimo en los dos | `evidencia/regresion-*.txt` | PASS |
| H4.S2.M1 a M5, M8 | Cada acto se confirma por separado: `PAGO_QR`, `TRANSFERENCIA` (también a un grupo) y `COMPRA`. Sin confirmación no se mueve ni se aparta saldo, y la de un acto no sirve para otro. Dos interruptores de convivencia, que en producción no se pueden apagar (`evidencia/regresion-4.txt`) | `CU04StepUpPorProposito`, `CU12TransferenciaConfirmada`, `CU13CompraConfirmada`, `CU12ConfirmacionCruzada`, `CU13ConvivenciaSinConfirmar`, `ArranqueSimulaciones` | PASS |
| H4.S2.M9 | El pago por QR en el local no cobra comisión, y está escrito en la configuración (`QR_COMISION_EN_EL_LOCAL=CERO`). Con una tarifa cargada para la tienda, el negocio recibe el importe entero | `CU12PagoANegocioPorQr` | PASS |
| H4.S2.M10 | Retiro y recarga se cotizan con los nombres del catálogo de `tarifas`. Antes, un precio cargado ahí no se cobraba y nadie se enteraba | `CU12ContraTarifasReal`, `CotizadorPorHttp` | PASS |
| H4.S2.M11 | Una cuenta nueva espera 24 horas: a las 23:59 se rechaza, a las 24:00 se puede. El rechazo dice desde cuándo. Se carga entre dos personas (`docs/operacion/espera-de-cuenta-nueva.md`) | `CuentaEnEspera`, `CU11RetiroRechazado`, `EnfriamientoDeCuentasPorRegistro` | PASS |
| H4.S2.M13 | El pacto de la compra con `publicidad`, probado de este lado: retener, marcar la entrega, pagar, liberar y leer la cuenta del negocio | `CU13PactoCompra`, `CU13PactoCompraEnConvivencia` | PASS |
| H4.S2.M14 | El aviso `qr_pagado` trae monto, moneda y negocio | `CU12SegundoFactorDelPago` | PASS |
| Revisión de R1 y T2 | Los hallazgos de la tabla «Corregido en la revisión» | `CU11RetiroSimultaneo`, `CU12ClaveCompartida`, `CU12PactoTarifas`, `CU12ContraTarifasReal`, `CU24AsientosConRolReal` | PASS |

## A medias
### H6.S1.M2 — Generados
- Qué anda: gateway, compose, Postman, catálogos (también `operaciones.json` y `flujos.json` del backoffice, autorizados por la orquestadora), ejemplos del simulado y clientes Dart.
- Qué no anda: `registrar_esquemas.py extraer --verificar` informa 32 esquemas con deriva. Ya estaban en `dev`; el único mío (`qr_pagado`) quedó al día en la corrección de la revisión; la primera versión de este reporte lo daba por hecho y no lo estaba.
- Qué falta exactamente: que cada servicio regenere los suyos.
- Dónde quedó: esta rama, compila.

### H6.S1.M3 — Entrega
- Qué anda: los dos PR abiertos. Qué no anda: faltan los PR de H4.S2.M12, M6 y M7. Qué falta exactamente: lo que dice cada fila de Pendiente. Dónde quedó: M6 preparado; el resto, sin empezar.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S2.M12 y M15 | TODO | Nada externo: confirmar la cuota pagada con saldo (`aportes`) y la compra en el mercado entre personas |
| H4.S2.M6 | TODO | El cambio está escrito en `…-h7`. E1 abre el PR y F1 lo fusiona, junto con las apps de E2 y E4 y `publicidad` de E3, y con el pacto publicidad → nucleo en verde |
| H4.S2.M7 | TODO | Que E7 se fusione |

## Hallazgos corregidos
| Gravedad | Qué pasaba | Dónde quedó |
|---|---|---|
| P0 | Con el rol real, **nadie** podía emitir, leer ni pagar un QR: la política de fila de `qr_transferencia` solo admite al sistema. Las pruebas no lo veían porque corrían como dueño de la base (`evidencia/rls-qr-antes.txt`) | `QrRepositorio` |
| P1 | En TEST todo retiro se rechazaba aun con la evidencia correcta | `SegundoFactorStepUp`, `SegundoFactorLocal` |
| P1 | Un retiro autorizado no salía nunca: nada lo despachaba | `DespachoDeRetiros` |
| P1 | El bloqueo de autoridad no frenaba el retiro: la persona no ve esa fila y el servicio leía «no hay» | `OrdenRetiroRepositorio.hayBloqueoDeAutoridad` |
| P1 | Con el encaje roto, un retiro ya pagado no se podía cerrar | `CU11InstruirRetiro` |
| Pruebas | Dos pruebas de recarga fallaban cada tanto: un trabajo programado de otro contexto les tomaba la orden | `src/test/resources/config/application.properties` |

## Corregido en la revisión
| Gravedad | Quién | Qué pasaba | Qué pasa ahora |
|---|---|---|---|
| P0 | R1, T2, E2 | Ningún pago por QR a un negocio salía: la clave que se mandaba a `tarifas` no era un UUID | Clave UUID estable por pago |
| P0 | E1 | Con cualquier tarifa cargada, `nucleo-financiero` no podía leer la respuesta de `tarifas`: ni retiro ni pago | Ignora los campos que no usa. También va en #991 |
| P0 | R1 | Otra cuenta podía cotizar antes por Bs 1 con la misma referencia y clave, y el retiro o el QR usaban ese precio | La cotización es de la cuenta que la pide (#991, integrado). Retirar 100,00 deja 97,00 y pagar 120,00 le deja 114,00 al negocio |
| P1 | R1 | Dos toques al retirar: el segundo recibía un rechazo | Los dos reciben la misma orden; la confirmación se gasta una vez |
| P2 | R1, E11 | Varios envíos juntos del primer retiro a una cuenta: cada tanto uno recibía un 409 de la base | Se turnan por cuenta. 250 cuentas nuevas con ocho envíos cada una: ninguna falla (`CU11MismaCuentaALaVez`; en rojo antes del arreglo) |
| P2 | E1 | Si la cuenta ya era de otra persona, la base respondía un error en vez de un rechazo | Se rechaza con AP-CU11-04 y no se pisa |
| P1 | T2 | Después de un reinicio, el reintento de un cobro se rechazaba hasta 24 horas | El pedido a `tarifas` sale siempre igual; probado con cinco arranques de Java (#991, integrado) |
| P1 | R2 | Retomar una compra con otra confirmación daba 409 en `publicidad` | De este lado ya devolvía lo hecho; ahora está probado para retiro, QR, transferencia y compra: no gasta la confirmación nueva ni mueve saldo |
| Prueba | E1 | La base de prueba se quedaba sin conexiones al sumar contextos, y `ObligacionConAliadosSemilla` dependía del orden de las clases | Los contextos ociosos sueltan sus conexiones; la prueba crea ella misma el caso que la rompía |
| Prueba | E1 | `CU17Listado` fallaba al azar cuando un UUID contenía «777» | Busca el importe, no los dígitos |
| P1 | R1 | Una clave ya usada en una transferencia marcaba como usado el QR de otro | Se rechaza (AP-CU12-06) y el QR queda intacto |
| P1 | R1 | El registro escribía importes junto al identificador de la persona | Solo identificadores |
| P1 | T2 | Con varios toques al pagar, algunos leían «no se te cobró nada» aunque se cobró | Todos reciben el comprobante; ante la duda, no se afirma que no se cobró |
| P1 | E1 | Con costo, dos toques al retirar: `tarifas` contesta «en proceso» o «ya estaba aceptada» y se tomaba como rechazo | Se espera y se sigue: cuatro toques, una orden |

Los dobles de `tarifas` ahora rechazan lo mismo que ella (sin token, clave que no es UUID, dos iguales a la vez), y `CU12ContraTarifasReal` la usa de verdad.

## Evidencia de dinero (regla 91.6)
Salida literal y consultas en `evidencia/dinero-91-6.txt`.

1. **Asientos.** Retiro de 300.00: debe 300.00 al saldo de la persona, haber 300.00 de custodia. Con costo: 100.00 = 98.00 de custodia + 2.00 de ingreso. Pago a un negocio de 150.00: debe a la persona, haber al negocio. Con la `tarifas` real y comisión: 120.00 = 114.00 del negocio + 6.00 de ingreso.
2. **Idempotencia.** El mismo retiro terminado dos veces: una transacción y un asiento. El mismo pago por QR dos veces, y ocho a la vez: uno solo.
3. **Cuadre.** Retiro más reversa: las dos cuentas del mayor en 0.00.
4. **Reversa.** CU-14 escribe el contra-asiento exacto y la orden queda REVERSADA.
5. **Redondeo.** No se divide ningún importe; quien recibe se lleva importe menos comisión. No hay residuo.

## Con qué rol se probó
- **`svc_nucleo_financiero`** (perfil `local`, por HTTP, `SET ROLE`): retiro completo y sus rechazos, mis retiros, QR entre personas y a un negocio, segundo factor, reversa y libro de asientos. En cada caso, la persona puede con lo suyo y otra no.
- **`svc_entregas`**: la lectura de «mi cuenta de cobro».
- **Dueño de la base**: el resto de la regresión, incluido `CU11DespachoDeRetiros` (el trabajo corre como sistema) y la **recarga**, que este trabajo no cambió y que no volví a probar con el rol del servicio.

## Seguridad (regla 90.6)
| Amenaza | Control | Prueba |
|---|---|---|
| Retirar a una cuenta ajena o recién cambiada | Se consulta a `entregas` en cada retiro, con el token de la persona | `CU11RetiroRechazado` |
| Usar la confirmación de un pago para otro | Ligada a billetera, QR y destinatario, importe, moneda y clave; un solo uso | `CU12SegundoFactorDelPago` |
| Encender una simulación en producción | El proceso no arranca | `ArranqueSimulaciones` |
| Leer o terminar el retiro de otro | 404 igual que si no existiera | `CU11RetiroDePuntaAPunta`, `MisRetirosWeb` |
| Leer el mayor sin rol | 403 y sin rastro; con rol, el rastro va en la misma transacción | `CU24LibroDeAsientos` |

| Usar la confirmación de un acto para otro | Propósito y huella propios por acto; se gasta en la misma transacción que mueve la plata | `CU12ConfirmacionCruzada`, `CU04StepUpPorProposito` |
| Apagar la confirmación en producción | El proceso no arranca; en otro perfil lo avisa al arrancar y en la métrica `segundo_factor_exigido` | `ArranqueSimulaciones` |
| Aprovechar el interruptor apagado con una evidencia falsa | Apagado solo perdona que falte: una presente se valida siempre | `CU13ConvivenciaSinConfirmar` |

Riesgo residual: en TEST los dos interruptores quedan apagados hasta que la app y publicidad manden la confirmación. Mientras tanto, ahí se transfiere y se compra sin ella.

## Entre servicios (regla 98.8)
- **Saltos.** Retiro: nucleo → entregas (cuenta) y tarifas (costo). Pago a un negocio: nucleo → publicidad (¿activo?) y tarifas (comisión). Todos fuera de la transacción, con tiempo máximo y circuito.
- **Contrato.** Con `entregas`, las dos mitades del pacto. Con `publicidad`: la consumidora del QR, y la productora de la compra (`publicidad-nucleo-financiero.json`).
- **Duplicado.** El mismo pedido dos veces y en paralelo, y dos réplicas del despacho a la vez: un solo efecto.
- **Contrato con `tarifas`.** Las dos mitades del pacto `nucleo-financiero-tarifas-pago-por-qr-y-retiro.json`: cotizar un pago, un retiro y una recarga, y aceptar el precio (una vez, otra vez y el de otra cuenta).
- **Dependido caído.** Se probó con un servidor local que tarda, contesta 500 o está apagado: el retiro y el pago se rechazan sin tocar el saldo.
- **Qué queda inconsistente.** Si el proveedor no contesta, la orden queda EN_PROCESO con el saldo retenido y el despacho vuelve a preguntar cada 30 segundos.

## No cubierto
- Los servicios reales corriendo juntos con esta versión. Con una anterior, T2 cargó, retiró y pagó por QR con los 17 servicios. Acá `entregas`, `publicidad` e `identidad` son dobles.
- Un proveedor de desembolso real: no hay ninguno contratado (P-15). Para conectarlo hará falta el número de cuenta, que hoy está cifrado en `entregas` y no sale de ahí.
- El servidor de TEST: no se tocó.
- Una traza distribuida de punta a punta y pruebas de carga.

## Qué hay que configurar en TEST
- `RETIRO_DESEMBOLSO_MODO=prueba` para poder terminar un retiro.
- `QR_NEGOCIO_DE_PRUEBA_SOCIO=<id de un socio ACTIVO>` para el QR de prueba.
- El parámetro `ENFRIAMIENTO_DE_CUENTA_DESTINO` de `tarifas` (en días, admite fracción): mientras no pase, la cuenta nueva no recibe retiros. **Hoy no tiene valor cargado: sin él la verificación de la cuenta responde 422 y nadie puede retirar** (lo halló T2). El usuario decidió 24 horas (valor `1`). Lo cargan dos personas: `docs/operacion/espera-de-cuenta-nueva.md`.
- `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` y `COMPRA_EXIGIR_SEGUNDO_FACTOR`: van en `false` en el compose de TEST hasta que la app y publicidad confirmen.

## Desvíos del plan
- El destino del retiro se guarda como copia enmascarada en `instrumento_fondeo`, para que el historial muestre a dónde fue.
- El segundo factor del pago por QR no estaba en el pedido: lo decidió el usuario durante el trabajo. El contrato pasó de 2.2.0 a 3.0.0; hoy ninguna app llama a `pagarQr`.
- Se entrega en dos PR, como piden las reglas de la tanda.

## Riesgos residuales
- Este PR integra #991, que debe entrar antes.
- `identidad` 2.7.0 se despliega **antes** que `nucleo-financiero` 3.0.0: con la anterior, la app no puede pedir la confirmación de un pago por QR.
- El valor por omisión de los interruptores en el compose de TEST es `false`. R1 lo marcó como P2; se dejó por decisión de la orquestadora, con comentario, hasta H4.S2.M6.
- El puerto viejo `ProveedorDeRetiro`, `instruirPago` y `ReconciliacionDeRetiros` siguen en el código, sin uso: deuda para otro trabajo.
- Cada retiro deja una línea en el rastro de lectura de la cuenta de cobro.
- El retiro del saldo de un socio no lo despacha este trabajo: sigue detrás de su bandera.

## Decisiones y ambigüedades
| # | Qué | A quién |
|---|---|---|
| A1 | Cerrada por el usuario: una sola cuenta para cobrar y retirar | — |
| A2 | Decidida por el usuario: el pago por QR en el local no cobra comisión. Está escrito en la configuración (H4.S2.M9) | — |
| A3 | El pago por QR consume el límite de transferencias: el catálogo no tiene uno propio | Cumplimiento |
| A4 | Cerrada por el usuario: el pago por QR pide siempre segundo factor | — |
| A5 | El costo del retiro va entero a ingresos; si lleva impuesto, hay que separar la línea | Contabilidad |
| A6 | Emiten el QR del negocio ADMIN y VENTAS, no ATENCIÓN | Usuario |
| A8 | Decidida por el usuario: la cuota pagada con saldo también se confirma. Falta implementarlo (H4.S2.M12) | — |
| A9 | Las inversiones no escriben asiento al debitar ni al rescatar | Contabilidad |
| — | El asiento de transferencias entre personas sigue sin decidir: no se implementó | Usuario |
