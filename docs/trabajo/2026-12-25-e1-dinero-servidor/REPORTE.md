> **AVANCE: 21 / 30 — 70,0 %.** Este reporte cubre el PR 1 (retiro, pago por QR y libro de asientos). Las microtareas H4.S2 van en el PR 2.

# Reporte — E1: dinero en el servidor

- Fecha: 2026-12-25 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/e1-dinero-servidor-20261225-h2` (PR 1), sobre `dev`
- Peldaño de evidencia: `VERIFIED_FUNCTIONAL_ONLY` por servicio, contra dobles HTTP de los servicios vecinos. No hubo un entorno con todos los servicios juntos.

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
| H6.S1.M1 | Regresión: `nucleo-financiero` 803 de integración, 158 unitarias y 179 web; `entregas` 265 de integración y 117 web; cobertura sobre el mínimo en los dos | `evidencia/regresion-*.txt` | PASS |

## A medias
### H6.S1.M2 — Generados
- Qué anda: gateway, compose, Postman, catálogos (también `operaciones.json` y `flujos.json` del backoffice, autorizados por la orquestadora), ejemplos del simulado y clientes Dart.
- Qué no anda: `registrar_esquemas.py extraer --verificar` informa 32 esquemas con deriva. Ya estaban en `dev`; el único mío (`qr_pagado`) quedó al día.
- Qué falta exactamente: que cada servicio regenere los suyos.
- Dónde quedó: esta rama, compila.

### H6.S1.M3 — Entrega
- Qué anda: PR 1 abierto. Qué no anda: el PR 2 no está abierto. Qué falta exactamente: cerrar H4.S2. Dónde quedó: en la rama sin sufijo.

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H4.S2.M1 a M5 | EN CURSO | Nada externo: es el PR 2 |
| H4.S2.M6 | TODO | Que E2 y E3 estén en `dev` |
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

## Evidencia de dinero (regla 91.6)
Salida literal y consultas en `evidencia/dinero-91-6.txt`.

1. **Asientos.** Retiro de 300.00: debe 300.00 al saldo de la persona, haber 300.00 de custodia. Con costo: 100.00 = 98.00 de custodia + 2.00 de ingreso. Pago a un negocio de 150.00: debe a la persona, haber al negocio.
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

Riesgo residual: la evidencia del pago por QR usa en este PR el propósito `RETIRO`, así que la auditoría de identidad la nombra mal. El PR 2 la pasa a `PAGO_QR`.

## Entre servicios (regla 98.8)
- **Saltos.** Retiro: nucleo → entregas (cuenta) y tarifas (costo). Pago a un negocio: nucleo → publicidad (¿activo?) y tarifas (comisión). Todos fuera de la transacción, con tiempo máximo y circuito.
- **Contrato.** Con `entregas`, las dos mitades del pacto. Con `publicidad`, solo la mitad consumidora: la productora es de publicidad.
- **Duplicado.** El mismo pedido dos veces y en paralelo, y dos réplicas del despacho a la vez: un solo efecto.
- **Dependido caído.** Se probó con un servidor local que tarda, contesta 500 o está apagado: el retiro y el pago se rechazan sin tocar el saldo.
- **Qué queda inconsistente.** Si el proveedor no contesta, la orden queda EN_PROCESO con el saldo retenido y el despacho vuelve a preguntar cada 30 segundos.

## No cubierto
- Los servicios reales corriendo juntos (entregas, publicidad, tarifas, identidad, Kafka): se usaron dobles HTTP.
- Un proveedor de desembolso real: no hay ninguno contratado (P-15). Para conectarlo hará falta el número de cuenta, que hoy está cifrado en `entregas` y no sale de ahí.
- El servidor de TEST: no se tocó.
- Una traza distribuida de punta a punta y pruebas de carga.

## Qué hay que configurar en TEST
- `RETIRO_DESEMBOLSO_MODO=prueba` para poder terminar un retiro.
- `QR_NEGOCIO_DE_PRUEBA_SOCIO=<id de un socio ACTIVO>` para el QR de prueba.
- El parámetro `ENFRIAMIENTO_DE_CUENTA_DESTINO` de `tarifas` (en días, admite fracción): mientras no pase, la cuenta nueva no recibe retiros.

## Desvíos del plan
- El destino del retiro se guarda como copia enmascarada en `instrumento_fondeo`, para que el historial muestre a dónde fue.
- El segundo factor del pago por QR no estaba en el pedido: lo decidió el usuario durante el trabajo. El contrato pasó de 2.2.0 a 3.0.0; hoy ninguna app llama a `pagarQr`.
- Se entrega en dos PR, como piden las reglas de la tanda.

## Riesgos residuales
- El puerto viejo `ProveedorDeRetiro`, `instruirPago` y `ReconciliacionDeRetiros` siguen en el código, sin uso: deuda para otro trabajo.
- Cada retiro deja una línea en el rastro de lectura de la cuenta de cobro.
- El retiro del saldo de un socio no lo despacha este trabajo: sigue detrás de su bandera.

## Decisiones y ambigüedades
| # | Qué | A quién |
|---|---|---|
| A1 | La cuenta de retiro es la misma que la de cobro. **Sin confirmar** | Usuario |
| A2 | El pago por QR en el local usa la comisión de la compra en la tienda (hoy, cero) | Usuario |
| A3 | El pago por QR consume el límite de transferencias: el catálogo no tiene uno propio | Cumplimiento |
| A4 | Cerrada por el usuario: el pago por QR pide siempre segundo factor | — |
| A5 | El costo del retiro va entero a ingresos; si lleva impuesto, hay que separar la línea | Contabilidad |
| A6 | Emiten el QR del negocio ADMIN y VENTAS, no ATENCIÓN | Usuario |
| A8 | La cuota pagada con saldo no pide segundo factor | Usuario |
| A9 | Las inversiones no escriben asiento al debitar ni al rescatar | Contabilidad |
| — | El asiento de transferencias entre personas sigue sin decidir: no se implementó | Usuario |
