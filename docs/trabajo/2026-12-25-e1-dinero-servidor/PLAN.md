# Plan — E1: dinero en el servidor (retiro, desembolso de prueba, QR de negocio y libro de asientos)

- Fecha: 2026-12-25 · Repos afectados: PasanakuBackend (`servicios/nucleo-financiero`, `servicios/entregas`, sus contratos, gateway y compose generados) · Predecesor: hallazgo H8-01 (`docs/trabajo/2026-10-16-tableros-por-rol`, ambigüedad A9)
- Rama: `claude/e1-dinero-servidor-20261225` (desde `dev` a1839f59)
- Resultado observable: una persona retira saldo a su cuenta de cobro verificada y ve la orden llegar a PAGADA o RECHAZADA; paga al instante con saldo el QR de un negocio activo; un operador consulta los asientos que eso dejó.
- Kill-test: con el rol real `svc_nucleo_financiero` y perfil `local`, `POST /billetera/retiros` hacia la cuenta que devuelve `GET /cuentas-bancarias/mia` responde 422, o la orden queda AUTORIZADA para siempre.

## Descubrimiento (hechos, con ruta)
| # | Hecho | Dónde |
|---|---|---|
| D1 | (a) confirmado: el destino se busca solo en `nucleo_financiero.instrumento_fondeo`; ninguna ruta de persona escribe ahí (la cuenta de cobro vive en `entregas.cuenta_bancaria_beneficiario`) | `OrdenRetiroRepositorio.instrumento`, `CU18RegistrarCuentaDestino` |
| D2 | (b) confirmado: con `local`/`test` y `doble-local=false`, `SegundoFactorLocal.verificado` devuelve siempre `false` y `SegundoFactorStepUp` está excluido por perfil. TEST corre con `local` (`despliegue/TEST.md`) | `SegundoFactorLocal`, `SegundoFactorStepUp` |
| D3 | (c) confirmado: ni `CU11RetirarSaldo.instruirPago` ni `RetirosConProveedor.despachar` tienen quien los llame; `docs/flujos` lo declara `sin-cablear` (H8-01) | `recarga-y-retiro.yaml` |
| D4 | `instruirPago` llama al proveedor ANTES de cambiar el estado; `RetirosConProveedor` marca EN_PROCESO, consulta, envía y vuelve a consultar. Se cablea el segundo | `RetirosConProveedor` |
| D5 | El retiro de una PERSONA no deja asiento en el mayor: `AsentarEnElMayorLoDelSocio` lo marca consumido `SIN_SOCIO` | `AsentarEnElMayorLoDelSocio.asentar` |
| D6 | El QR interno NO admite billetera de socio: `emitir` exige `ctx.usuarioId == cuenta.usuarioId` y la de socio no tiene usuario | `QrInterno.emitir` |
| D7 | **P0 nuevo.** Con el rol real, un participante no puede emitir, leer ni pagar NINGÚN QR: la política de fila de `qr_transferencia` es solo de sistema y `QrRepositorio` no usa `comoSistema`. Las pruebas no lo ven porque corren como dueño de la base | `evidencia/rls-qr-antes.txt` |
| D8 | `CU11InstruirRetiro.preparar` exige encaje también a una orden EN_PROCESO: con el encaje roto, un pago ya hecho no se podría cerrar (contradice R-BIL-11b) | `CU11InstruirRetiro` |
| D9 | La recarga ya tiene simulación completa (`/recargas-de-prueba/{id}/pago`): no le falta nada salvo el flag, que en `local` viene fijo en `prueba` | `application-local.yml` |

## Estándares consultados y qué cambiaron en el diseño
| Fuente | Qué dice | Qué cambió acá |
|---|---|---|
| [Reglamento Delegado (UE) 2018/389, art. 5](https://eur-lex.europa.eu/eli/reg_del/2018/389/oj/eng) (vinculación dinámica) | El código de autenticación es específico del importe y del beneficiario; si cambian, se invalida | TEST usa el validador REAL (`SegundoFactorStepUp`), que ya compara `ligadura` (cuenta, destino, monto, clave). No se «arregla» encendiendo el doble |
| [Directiva 2009/110/CE](https://eur-lex.europa.eu/eli/dir/2009/110) (dinero electrónico, art. 7 y Título III) | Salvaguarda de los fondos y reembolso del saldo al titular | Sin proveedor habilitado el retiro se RECHAZA antes de retener (antes quedaba retenido sin fecha). El asiento reduce a la vez el pasivo con la persona y la custodia |
| ISO 20022 `pacs.002` ([BIS Nexus](https://docs.bis.org/nexus/messaging-and-translation/message-pacs.002-payment-status-report), [Payments Canada](https://www.payments.ca/sites/default/files/RTR_FItoFI_PaymentStatusReport_pacs.002.pdf)) | El estado del pago lo informa el que liquida: en proceso, liquidado o rechazado | El doble contesta PENDIENTE al instruir y recién después CONFIRMADO/RECHAZADO; EN_PROCESO nunca se interpreta como rechazo |
| EMVCo QR presentado por el comercio ([EMVCo](https://www.emvco.com/emv-technologies/qr-codes/), [HKMA](https://www.hkma.gov.hk/media/chi/doc/key-functions/financial-infrastructure/infrastructure/retail-payment-initiatives/Common_QR_Code_Specification.pdf)) | Estático reutilizable sin importe; dinámico con importe y de un solo uso; quien paga ve el nombre del comercio | Se reusan ESTATICO/DINAMICO; `leerQr` suma el nombre verificado del negocio. No se afirma interoperabilidad |
| [draft-ietf-httpapi-idempotency-key-header-09](https://www.ietf.org/archive/id/draft-ietf-httpapi-idempotency-key-header-09.html) | Misma clave con otro contenido: se falla, no se devuelve el resultado viejo | El pago al negocio compara cuenta, importe y QR antes de devolver el comprobante repetido |

No verificado: el texto completo de EMVCo y del conjunto de códigos externos de ISO 20022 (los buscadores devolvieron fragmentos y guías de implementación).

## Alcance
- IN: lo de arriba, solo en `servicios/nucleo-financiero`, `servicios/entregas` (campo `moneda` en «mi cuenta»), contratos, `scripts/modelo.py` (prefijo), archivos generados de gateway/compose/postman, `docs/flujos` del retiro.
- OUT: `apps/*`, `servicios/publicidad`, `conversaciones`, `identidad`; archivos del PR #971 (`AsientoRepositorio`, `SobreDeEvento`, `ConsumoDeComisionDevuelta*`, README de nucleo); asiento de transferencias entre personas; retiro del socio (sigue detrás de su bandera); proveedor real de desembolso.
- Ambigüedades registradas:
  - **A1** La cuenta de retiro es la misma que la de cobro. Supuesto dado por la orquestadora, CERRADA por el usuario (2026-12-25): una sola cuenta.
  - **A2** El pago por QR en el local usa el mismo hecho generador de `tarifas` que la compra en la tienda (`COMPRA_A_ALIADO`, hoy gratuito). CERRADA por el usuario: comisión cero, explícita (H4.S2.M9).
  - **A3** Consume el límite `TRANSFERENCIA`: el catálogo no tiene uno de compra y no se inventa (97.5.4) → Cumplimiento.
  - **A4** CERRADA (usuario, 2026-12-25, por la orquestadora): el pago por QR pide SIEMPRE segundo factor, cobre una persona o un negocio (H4.S1.M5). Siguen abiertas, sin tocar: la transferencia entre personas sin QR y la compra en la tienda → usuario.
  - **A7** La evidencia del pago por QR usa el propósito `RETIRO` de identidad (el único que se liga a cuenta, destino, monto y clave para una persona). `AtaduraDeEvidencia` es solo para operadores, y un propósito propio (`PAGO_QR`) toca además `CU04StepUp`, `LigaduraDeRetiro` y un CHECK de la base de identidad, fuera de lo autorizado → orquestadora.
  - **A5** El costo del retiro va entero a ingresos (hoy es gratuito); si algún día lleva impuesto hay que separar la línea → Contabilidad.
  - **A8** Cerrada por el usuario (2026-12-25): la cuota pagada con saldo también pide segunda confirmación. Ver H4.S2.M12.
  - **A9** El débito y el rescate de inversiones no escriben asiento (C-5, lo confirmó E11 leyendo `CU13EjecutarConDestino` y `CU12AcreditarRescate`): fuera de alcance → Contabilidad.
  - **A6** Emiten QR del negocio ADMIN y VENTAS; ATENCIÓN no → usuario.

## H1 — Contrato publicado para E2
**CA:** Dado E2 sin el servidor, cuando lee la rama, entonces tiene rutas, campos y códigos para retiro, simulación y QR.
**DoD:** contrato válido + clientes generados. **Estado:** HECHO (2026-12-30, plata-hecha)

### H1.S1 — Contrato OpenAPI
**CA:** aditivo sobre 2.1.0. **DoD:** compila la interfaz generada. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `nucleo-financiero.yaml` 2.2.0 y `entregas.yaml` 5.2.0 | Solo agrega | `./gradlew :servicios:nucleo-financiero:compileJava` → exit 0 | HECHO (exit 0; 2.2.0 y 5.2.0) |
| H1.S1.M2 | Empujar y avisar a la orquestadora | Mensaje entregado | `git ls-remote` + send_message | HECHO (rama publicada en 9e32f239 y avisada) |

## H2 — Retiro de punta a punta
**CA:** Dada una cuenta de cobro verificada y fuera de enfriamiento, cuando la persona retira con evidencia ligada, entonces el saldo se retiene, la orden sale sola al proveedor y termina PAGADA (con asiento) o RECHAZADA (saldo devuelto).
**DoD:** integración con PostgreSQL real y rol real + regresión CU11. **Estado:** HECHO (2026-12-30, plata-hecha)

### H2.S1 — Destino y segundo factor
**CA:** Solo la cuenta propia, verificada y pasada su espera. **DoD:** tests dirigidos. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | `entregas` informa `moneda` en «mi cuenta» | El campo viaja | `:servicios:entregas:webTest --tests '*CuentaDeCobro*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H2.S1.M2 | `nucleo` pregunta a `entregas` y espeja el destino | Correcto / límite / inválido del contrato (regla 65) | `integrationTest --tests '*CU11RetiroRechazado*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H2.S1.M3 | En `local`/`test` valida el step-up real salvo `doble-local=true`; el doble no puede existir en producción | Bean correcto por perfil | `--tests '*ArranqueSimulaciones*' --tests '*ArranqueProduccion*'` PASS | HECHO (`evidencia/regresion-2.txt`) |
| H2.S1.M4 | `entregas` responde «mi cuenta» con su rol real `svc_entregas` | La propia sí, la ajena no | `:servicios:entregas:integrationTest --tests '*CU18MiCuentaConRolReal*'` PASS | HECHO (`evidencia/regresion-2.txt`) |

### H2.S2 — Despacho y resolución
**CA:** Ninguna orden queda retenida sin quien la mueva. **DoD:** tests dirigidos. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S2.M1 | Trabajo que despacha AUTORIZADA y resuelve EN_PROCESO | Repetirlo no paga dos veces | `--tests '*CU11Despacho*'` PASS | HECHO (`evidencia/regresion-2.txt`) |
| H2.S2.M2 | Sin proveedor habilitado se rechaza antes de retener | AP-CU11-15 y saldo intacto | idem | HECHO (`evidencia/regresion-2.txt`) |
| H2.S2.M3 | El encaje no frena el cierre de una orden EN_PROCESO (D8) | Orden pagada se cierra con encaje roto | idem | HECHO (`evidencia/regresion-2.txt`) |
| H2.S2.M4 | La persona lista y ve sus retiros | Ajeno → 404 | `webTest --tests '*MisRetiros*'` PASS | HECHO (`evidencia/regresion-1.txt`) |

### H2.S3 — Asiento y reversa
**CA:** debe = haber y la reversa deja las cuentas en 0. **DoD:** evidencia 91.6. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S3.M1 | Asiento del retiro de la persona en la misma transacción del pago | D saldo usuarios / H custodia + ingresos | `--tests '*CU11RetiroDePuntaAPunta*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H2.S3.M2 | CU-14 lo reversa con contra-asiento y la orden queda REVERSADA | Saldos por cuenta en 0 | idem | HECHO (`evidencia/regresion-1.txt`) |

## H3 — Simulación solo de prueba
**CA:** Con flag y perfil de prueba se resuelve un desembolso; en producción el proceso no arranca con el flag.
**DoD:** arranque por perfil. **Estado:** HECHO (2026-12-30, plata-hecha)

### H3.S1 — Doble del desembolso
**CA:** El doble solo contesta como proveedor. **DoD:** tests dirigidos. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Doble `RETIRO_DESEMBOLSO_MODO=prueba` y ruta `/pagos-de-prueba/retiros/{id}/desembolso` | PAGADO, RECHAZADO; ajeno 404 | `--tests '*CU11RetiroDePuntaAPunta*'` y `webTest --tests '*PagosDePrueba*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H3.S1.M2 | Guardia: fuera de `local`/`test` el flag impide arrancar | Contexto no levanta | `--tests '*ArranqueSimulaciones*'` PASS | HECHO (`evidencia/regresion-2.txt`) |

## H4 — Pago inmediato a un negocio por QR
**CA:** Dado el QR de un negocio ACTIVO, cuando una persona paga, entonces el negocio tiene el saldo al instante, una sola vez y con asiento.
**DoD:** integración + rol real. **Estado:** A MEDIAS (2026-12-30): H4.S1 hecha; de H4.S2 queda M6 a medias

### H4.S1 — QR
**CA:** El QR interno funciona con el rol real. **DoD:** tests dirigidos. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Arreglar D7: QR entre personas con el rol real | Emitir, leer y pagar PASS como `svc_nucleo_financiero` | `--tests '*CU12PagoPorQrRechazado*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H4.S1.M2 | El negocio emite su QR | ADMIN/VENTAS sí, ATENCIÓN 403, ajeno 404 | `--tests '*CU12PagoPorQrRechazado*'` y `webTest --tests '*QrDeSocio*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H4.S1.M3 | Leer y pagar un QR de negocio | Suspendido o sin respuesta → no se paga; doble pago → uno solo | `--tests '*CU12Pago*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H4.S1.M4 | QR de prueba de un negocio configurado | 404 sin flag | `--tests '*CU12PagoANegocioPorQr*'` PASS | HECHO (`evidencia/regresion-1.txt`) |
| H4.S1.M5 | `pagarQr` exige evidencia ligada (persona, billetera, QR y destinatario, importe, moneda, clave), de un solo uso; contrato 3.0.0 | Sin ella AP-CU12-15; vencida, usada o de otra cosa AP-CU12-16; el reintento idéntico no la pide | `integrationTest --tests '*CU12PagoPorQr*' --tests '*CU12SegundoFactor*'` PASS | HECHO (`evidencia/regresion-2.txt`) |

### H4.S2 — Confirmación propia para cada acto (PR 2)
**CA:** Dada una persona, cuando transfiere o compra sin su segundo factor, entonces no se mueve ni se aparta saldo; y la confirmación de un acto no sirve para otro.
**DoD:** matriz de cruce entre los cuatro propósitos con el rol real. **Estado:** A MEDIAS (2026-12-30): todas las filas hechas menos M6 (a medias, ver su nota); M12 descartada por el dueño
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S2.M1 | identidad firma `PAGO_QR`, `TRANSFERENCIA` y `COMPRA` (2.7.0) | Cada uno con su huella del pacto; sin ligadura AP-CU04-12 | `:servicios:identidad:integrationTest --tests '*CU04StepUp*'` PASS | HECHO (`evidencia/regresion-4.txt`) |
| H4.S2.M2 | `transferirSaldo` exige la evidencia, también hacia un grupo | Sin ella AP-CU12-15; de otro acto AP-CU12-16; reintento igual | `integrationTest --tests '*CU12TransferenciaConfirmada*'` PASS | HECHO (`evidencia/regresion-4.txt`) |
| H4.S2.M3 | `retenerSaldo` de una compra exige la evidencia que transporta publicidad | AP-CU13-12 / AP-CU13-13 | `integrationTest --tests '*CU13CompraConfirmada*'` PASS | HECHO (`evidencia/regresion-4.txt`) |
| H4.S2.M4 | Cruce de los cuatro actos | Solo pasa la evidencia propia | `integrationTest --tests '*CU12ConfirmacionCruzada*'` PASS | HECHO (`evidencia/regresion-4.txt`) |
| H4.S2.M5 | Interruptores de convivencia: encendidos por omisión, apagados solo en TEST desplegado, con aviso al arrancar y métrica; en producción impiden arrancar | Contexto no levanta en producción | `integrationTest --tests '*ArranqueSimulaciones*'` PASS; con los nombres de variable del compose, `*CU13ConvivenciaSinConfirmar*` PASS | HECHO (`evidencia/regresion-4.txt`) |
| H4.S2.M8 | AP-CU04-11 informa desde cuándo se puede volver a confirmar (`detalle.habilitadoDesde`) | La persona recibe la fecha, con el rol real | `:servicios:identidad:integrationTest --tests '*CU04StepUpDePersonaConRolReal*'` PASS | HECHO (`evidencia/regresion-4.txt`) |
| H4.S2.M9 | Comisión cero del pago por QR, explícita en la configuración (decisión del usuario) | Con una tarifa cargada para la tienda, el QR sigue en cero | `integrationTest --tests '*CU12PagoANegocioPorQr*'` PASS | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` `CU12PagoANegocioPorQrTest` 5/5: con tarifa cargada la comisión en el local es cero. `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12PagoANegocioPorQrTest.java:84`. Entró con `417ba10459` (PR #1208). Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H4.S2.M10 | Cotizar retiro y recarga con los nombres del catálogo de `tarifas` (hallazgo de T2) | Con una tarifa cargada en el catálogo, se cobra | `integrationTest --tests '*ContraTarifasReal*'` PASS | HECHO (2026-12-30, plata-hecha): `:servicios:nucleo-financiero:integrationTest` `*ContraTarifasReal*` 9/9 con la `tarifas` real y `RETIRO_EJECUTADO`; recarga con `RECARGA_ACREDITADA` en `CotizadorPorHttpTest` (con doble). `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU12ContraTarifasRealTest.java:51`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H4.S2.M11 | 24 horas de espera para una cuenta nueva (decisión del usuario): unidad, borde y cómo se carga | 23:59 rechaza, 24:00 deja, y el rechazo dice desde cuándo | `:servicios:nucleo-financiero:integrationTest --tests '*CU11RetiroRechazado*'` PASS | HECHO (2026-12-30, plata-hecha): `CU11RetiroRechazadoTest` 10/10 (el rechazo dice desde cuándo), `EnfriamientoDeCuentasPorRegistroTest` 4/4 (1 día = 24 h) y el borde 23:59 / 24:00, agregado hoy: `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/dominio/EsperaDeCuentaNuevaTest.java:23`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H4.S2.M12 | Segunda confirmación al pagar una cuota con saldo (`PAGO_CUOTA`, decisión del usuario) | Sin ella no se mueve saldo | pruebas de `aportes` e identidad | DESCARTADO (decisión del dueño, 2026-12-30): pagar una cuota con saldo no pide una segunda confirmación. No pide código. |
| H4.S2.M6 | Encender los dos interruptores en TEST: la omisión de `docker-compose.coolify.yml` pasa a `true` | Los dos en `true` en el compose desplegado | `python3 scripts/generar_compose.py --coolify` sin diff | A MEDIAS: **anda** `COMPRA_EXIGIR_SEGUNDO_FACTOR` (exige por omisión) y la app manda la confirmación de transferir (pruebas de la app en verde). **No anda:** `docker-compose.coolify.yml` deja `TRANSFERENCIA_EXIGIR_SEGUNDO_FACTOR` en `false` por omisión (`scripts/generar_compose.py:804`), así que sin variable en Coolify se transfiere sin código, contra la decisión del dueño. **Falta:** encenderlo (dueño o F1): la variable en `true` en Coolify de TEST, probar una transferencia desde el teléfono, y después cambiar la omisión y regenerar. No se tocó: este lote no enciende interruptores |
| H4.S2.M7 | El correo del código dice qué se autoriza | Un texto por operación, sin cuenta ni importe | `:servicios:identidad:test --tests '*PlantillaCorreo*'` PASS | HECHO (`docs/trabajo/2026-12-27-cierre-dinero/evidencia/m7-correo.txt`) |
| H4.S2.M18 | Transferir: distinguir «no se pudo comprobar» de «no existe», rechazar transferirse a una misma y mensajes claros para importe cero o texto inválido (P2 de A1) | Cada caso con su mensaje | servidor: `*ResolverDestino*` (plan e1-transferir-claro); app: `flutter test test/widget/pantalla_transferir_test.dart` PASS | HECHO (`docs/trabajo/2026-12-27-cierre-dinero/evidencia/m6-transferir.txt`) |

## H5 — Libro de asientos para operadores
**CA:** Un operador con permiso filtra por operación, fecha y cuenta, pagina sin repetir y su lectura queda registrada.
**DoD:** integración + matriz negativa. **Estado:** HECHO (2026-12-30, plata-hecha)

### H5.S1 — Consulta
**CA:** solo lectura, paginada. **DoD:** tests dirigidos. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | `GET /contabilidad/asientos` y `/{id}` con rastro de lectura | Páginas disjuntas; sin permiso 403 | `--tests '*LibroDeAsientos*'` PASS | HECHO (`evidencia/regresion-2.txt`) |

## H6 — Regresión y entrega
**CA:** nada de lo existente se rompe. **DoD:** gates. **Estado:** HECHO (2026-12-30, plata-hecha)

### H6.S1 — Gates
**CA:** verde. **DoD:** salidas pegadas. **Estado:** HECHO (2026-12-30, plata-hecha)
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Regresión de `nucleo-financiero` y `entregas` | 0 fallos | `check`, `test`, `webTest`, `integrationTest` | HECHO (`evidencia/regresion-2.txt`) |
| H6.S1.M2 | Generados al día (gateway, compose, postman, catálogos, flujos) | sin deriva | scripts `--verificar` | HECHO (2026-12-30, plata-hecha): `registrar_esquemas.py extraer --verificar`: 312 en el código, 312 en disco, 0 con deriva; `scripts/regenerar.sh`: sin cambios. `scripts/regenerar.sh:1`. Evidencia: `evidencia/cien-plata-hecha-20261230.txt` |
| H6.S1.M3 | REPORTE, PR a `dev` y aviso | PR abierto | URL del PR | HECHO (2026-12-30, plata-hecha): PR #1162 fusionado, `9ab76f4d8c` en `dev` (ancestro de `origin/dev`, comprobado con git). PR #1036 (`8fda1af6e8`) y #1162; M9 a M11 entraron con `417ba10459`. Lo de M6 sigue en su fila. |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| No hay proveedor de desembolso contratado (P-15) | En producción no se retira | Rechazo claro antes de retener; el puerto `ProveedorDeRetiros` queda listo |
| `entregas` caído | No se puede retirar | Falla cerrado, AP-CU11-18, nada retenido |
| `entregas`/`publicidad` reales no corren juntos en estas pruebas | Integración no observada | Dobles HTTP en tres niveles (regla 65), declarados en el REPORTE |
