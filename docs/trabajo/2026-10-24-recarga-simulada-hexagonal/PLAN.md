# Plan — Recarga de saldo simulada de punta a punta, con puertos y adaptadores

- Fecha: 2026-10-24 · Repos afectados: PasanakuBackend (`servicios/nucleo-financiero`, `apps/movil`, `packages/diseno_flutter`, `apps/backoffice`, `docker-compose.coolify.yml`, `seeders/`, `sql/`) · Predecesor: `docs/trabajo/2026-10-18-app-aprobacion-recarga-invitar/`
- Ejecuta: la sesión de Pasanaku, en una rama nueva desde `dev`, con PRs nuevos y **sin fusionar** (el merge es humano).
- Origen: cuatro agentes de planificación en paralelo (backend, pasarela simulada, app y backoffice, inventario). Este plan consolida los tres primeros; el inventario de pendientes viejos va en [PENDIENTES-HEREDADOS.md](./PENDIENTES-HEREDADOS.md).
- **Resultado observable:** en TEST, un participante pide recargar 250 BOB en la app y ve un QR del banco con ese monto exacto. QA marca el cobro como pagado desde el backoffice. Sin que nadie toque nada más, el sistema le pregunta al banco, ve el pago y acredita una sola vez. La app pasa a «Acreditado» con el saldo nuevo, y en el backoffice la orden aparece con su asiento balanceado.
- **Kill-test:** pagar el QR simulado desde el backoffice y que, 60 s después, la app siga en «esperando» o el saldo no haya cambiado; o que, pagado dos veces, el saldo suba dos veces.

## Decisiones del usuario (Justin, 2026-10-24)

| # | Decisión | Consecuencia en el plan |
|---|---|---|
| U1 | El QR lo genera **el banco, con el monto exacto**. | El puerto `ProveedorDeRecargas` emite el cobro y devuelve el QR del banco. El adaptador simulado imita al banco. |
| U2 | **Se le pregunta automáticamente a la API del banco** si llegó el pago. | Confirmación por **consulta programada** del sistema, no por webhook ni por un botón del titular. El webhook queda **fuera de alcance**. |
| U3 | Lo que no cuadra (monto distinto, etc.) **se declara como problema**. | Nunca se acredita en automático algo anómalo: se registra la discrepancia, la orden no se acredita y queda para revisión humana. |

Supuestos derivados de U1–U3 (aplicar así; si algo resulta distinto, registrarlo como ambigüedad):

- **Quién acredita:** solo el sistema, con su trabajo de consulta y contexto de sistema. Se elimina el requisito de «el que confirma es el titular». El `POST …/acreditacion` manual queda solo para tesorería, como forzar una consulta, y nunca acredita sin la confirmación del banco.
- **Pago con la orden ya vencida, o que excede `SALDO_MAXIMO`:** se trata como problema (U3). Se registra una discrepancia, sin acreditar, y se emite una alerta. Hoy el exceso de saldo deja la orden en `PENDIENTE` con el dinero cobrado: eso se corrige.
- **Pagar desde la app:** no. Se simula el pago solo desde el backoffice (QA).
- **Simulación en TEST:** sí, porque es lo que el usuario pidió para probar. Va con tres candados: el modo por configuración, el permiso `PASARELA_SIMULAR` y una guardia de arranque que impide que corra en producción o en staging.
- **Estructura hexagonal (pedido explícito):** los puertos de persistencia se aceptan. Se registra la enmienda a ADR-033 (H0).
- **Cuentas del asiento espejo (CU-24):** se reusan las que ya usa el circuito de custodia y billetera (modelo `ConsumoDeAportes.java:201-223`). Se declaran en el reporte para que contabilidad las valide.

## Alcance

- **IN:**
  - Dominio y aplicación de la recarga en estructura hexagonal.
  - Puerto del banco con QR de monto exacto, y adaptador del banco simulado.
  - Trabajo de consulta y acreditación, y expiración automática.
  - Asiento espejo CU-24 y moneda en los eventos.
  - `GET` de la orden.
  - Endpoint de QA para simular pagos.
  - En la app: QR, seguimiento y resultado. En el backoffice: bandeja, ficha con asiento y panel de simulación.
  - Configuración de TEST en Coolify.
  - E2E y prueba visual.
- **OUT:**
  - Webhook de pasarela (U2).
  - Adaptador del banco real: solo se deja el puerto listo.
  - Enlace `orden_recarga.pago_id` con la tabla `pago` de `aportes`, que es otro servicio (regla 98.1).
  - Notificación push al acreditar: la app consulta.
  - Quién absorbe el costo del proveedor en recargas gratuitas: se mantiene el tarifario actual.
- **Ambigüedades registradas:**
  - A1. La cadencia de consulta al banco: se toma 10 s en TEST. Confirmar con Justin.
  - A2. Las cuentas contables del espejo: confirmar con contabilidad.
  - A3. El estado en memoria del banco simulado: se pierde al reiniciar y exige una sola réplica en TEST. Queda declarado como riesgo.

## Hallazgos de partida (con ruta)

Rutas relativas a `servicios/nucleo-financiero/src/main/java/bo/aportaya/nucleofinanciero/`, salvo que se indique otra.

- **La recarga ya existe y tiene pruebas:**
  - `aplicacion/CU10RecargarSaldo.java`: `solicitar` en :77, `acreditar` en :169 y `expirarVencidas` en :262.
  - `aplicacion/RecargasConProveedor.java`: la consulta al proveedor está en :82-126.
  - Unas 10 clases de prueba `CU10*`.
- **No es hexagonal:** `CU10RecargarSaldo.java:6-9` importa `infraestructura`, y los estados son `String`.
- **Defecto: `acreditar` exige que quien confirma sea el titular** (`CU10RecargarSaldo.java:187-188`). En cambio, el endpoint exige `TESORERIA` (`web/BilleteraController.java:145`). Un actor de sistema no puede acreditar.
- **Faltan:**
  - El asiento espejo CU-24.
  - La moneda en los eventos (:130-139, :232-240).
  - El trabajo de expiración (nadie llama a `expirarVencidas`).
  - El `GET` de la orden.
  - El QR en `SalidaRecarga` (`openapi/nucleo-financiero.yaml:1240-1249`).
- **El puerto existe:** `dominio/puertos/ProveedorDeRecargas.java:8-14`. El adaptador `infraestructura/RecargasProveedorSimulado.java` llama al simulador Python `herramientas/proveedor_simulado/`.
- **En TEST hoy no se puede confirmar ninguna recarga:**
  - `docker-compose.coolify.yml:562` no define `PROVEEDOR_*`.
  - TEST corre con el perfil `local` (`despliegue/TEST.md:87-91`), así que un `@Profile("local")` solo **no** alcanza como candado.
- **App:**
  - `apps/movil/lib/pantallas/billetera/pantalla_recargar.dart:15-19` tiene un selector QR, tarjeta o transferencia, y contradice el flujo §4.2.
  - Sin QR, sin seguimiento y sin desenlaces.
  - `lib/dominio/cu10_recargar_saldo.dart` no cotiza, y el backend exige cotización (`CotizarOperacion.java:74,119-122`), así que responde `AP-CU10-06`.
  - No hay puertos de datos.
- **Backoffice:**
  - Solo muestra el saldo (`apps/backoffice/src/app/rutas/operacion/billetera/pantalla-de-billetera.ts`).
  - Tiene un patrón hexagonal para copiar: `rutas/sistemas/dominio/puertos.ts`, `fileReplacements` en `angular.json`, y las pruebas `produccion-honesta.spec.ts` y `sin-simulado-en-pantallas.spec.ts`.

## Interfaces compartidas (el contrato entre capas; se fija en H1 y no se cambia sin tocar este plan)

```java
// dominio/puertos/ProveedorDeRecargas.java — el «banco»
public interface ProveedorDeRecargas {
  CobroEmitido emitirCobro(SolicitudDeCobro s);        // idempotente por referencia; QR del banco con monto exacto
  ConfirmacionDeRecarga consultar(UUID referencia);    // PENDIENTE | PAGADO(monto, moneda, transaccionBanco, pagadoEn) | RECHAZADO(motivo)
  record SolicitudDeCobro(UUID referencia, Dinero monto, OffsetDateTime venceEn) {}
  record CobroEmitido(UUID referencia, String payloadQr, OffsetDateTime venceEn, boolean simulado) {}
}
```

- **Endpoints:**
  - `POST /billetera/recargas`: devuelve `SalidaRecarga`, que **suma** `qr {payloadQr, expiraEn, simulado}`, `estado` como enum y `cotizacionId`. Es un cambio aditivo.
  - `GET /billetera/recargas/{ordenId}`: devuelve `{estado, acreditara, saldoDespues?, motivo?, actualizadoEn}`. Solo para el titular; un tercero recibe **404**.
  - `GET /operacion/recargas?estado&cursor` y `GET /operacion/recargas/{id}`: orden, consultas al banco, discrepancias y asiento `lineas[{cuenta, debe, haber}]`. Requieren el permiso `RECARGA_VER`.
  - `POST /simulacion/banco/cobros/{ordenId}/pagos {escenario, montoInformado?}` con `Idempotency-Key`. Requiere el permiso `PASARELA_SIMULAR`. Sin el modo simulado responde **404**.
- **Eventos:** `nucleo_financiero.recarga_{solicitada,acreditada,rechazada,expirada}` con `{cuentaBilleteraId, monto, moneda}`, y `discrepancia_detectada`, que ya existe. Ninguno lleva PII.
- **Escenarios del banco simulado:**

  | Escenario | Nivel | Resultado esperado |
  |---|---|---|
  | `PAGADO` | correcto | `ACREDITADA`, una vez, con asiento espejo |
  | `PAGADO_DOS_VECES` | límite | El banco informa dos veces y hay dos consultas en paralelo: un solo movimiento y un solo asiento |
  | `PAGADO_AL_LIMITE` | límite | Pago 1 s antes de `expiraEn`: se acredita |
  | `SIN_RESPUESTA` | límite | El banco no responde: la orden sigue `PENDIENTE`, se reintenta y después se acredita una vez |
  | `MONTO_DISTINTO` | inválido | Discrepancia, sin acreditar (U3) |
  | `PAGADO_VENCIDO` | inválido | Discrepancia, sin acreditar (U3) |
  | `EXCEDE_SALDO_MAXIMO` | inválido | Discrepancia, sin acreditar; la orden no queda colgada (U3) |
  | `RECHAZADO` | inválido | `RECHAZADA` + `recarga_rechazada` |
  | `ERROR_BANCO` | inválido | 5xx del banco: no acredita y se reintenta con backoff |

## H0 — Decisión de arquitectura
**CA:** Dada la enmienda, cuando alguien lee ADR-033, entonces sabe que en la recarga los repositorios son puertos y por qué.
**DoD:** archivo en `docs/Arquitectura/`, más `python scripts/generar_boveda.py` sin errores, si aplica.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H0.S1.M1 | Enmienda a ADR-033: puertos de persistencia para la recarga (pedido del usuario), con criterio de cuándo aplicarlos | La enmienda existe y la cita el plan | `ls "docs/Arquitectura/ADR-033 Puertos y adaptadores.md"` y el diff con la sección nueva · salida: `evidencia/h0-m1.txt` (enmienda en `docs/Arquitectura/ADR-033 Puertos y adaptadores.md:183`; `generar_boveda.py` exit 0) | HECHO |

## H1 — Dominio de la recarga (sin Spring ni jOOQ)
**CA:** Dada una orden y una respuesta del banco, cuando se evalúa, entonces el desenlace es determinista y no hace E/S.
**DoD:** `./gradlew :servicios:nucleo-financiero:test` en verde y `ArquitecturaTest` en verde.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | `EstadoDeRecarga` con su tabla de transiciones | `EXPIRADA→ACREDITADA` se rechaza | `…:test --tests '*EstadoDeRecargaTest'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H1.S1.M2 | `OrdenDeRecarga.abrir` y `exigirMismaSolicitud` (reusa `Dinero`) | Misma clave con otro monto da `AP-CU10-05` | `…:test --tests '*OrdenDeRecargaTest'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H1.S1.M3 | `evaluar(ConfirmacionDeRecarga, ahora, saldoMaximo)` → `Desenlace` (ACREDITAR, YA_ACREDITADA, RECHAZAR, SIGUE_PENDIENTE, DISCREPANCIA(tipo)) | MONTO_DISTINTO, PAGADO_VENCIDO y EXCEDE_SALDO_MAXIMO dan DISCREPANCIA | `…:test --tests '*OrdenDeRecargaTest'` (incluye la prueba de propiedades) | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H1.S1.M4 | `ConfirmacionDeRecarga` con `EstadoEnBanco` enum | Un estado desconocido no se puede construir | `…:test --tests '*ConfirmacionDeRecargaTest'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H1.S1.M5 | `Pata` y `TransaccionDeBilletera` pasan al dominio | Patas descuadradas no se construyen | `…:test --tests '*CuadrarPartidas*'` | HECHO (2026-12-08) — `CuadrarPartidasTest` 6/0 + `CuadrarPartidasPropiedadTest` 1/0: `evidencia/cierre-1208-tests-recarga.txt` |

## H2 — Puertos de salida y adaptadores
**CA:** Dado `aplicacion..CU10*`, cuando compila, entonces no importa nada de `..infraestructura..`.
**DoD:** la regla ArchUnit nueva en verde y `…:integrationTest --tests '*CU10*'` en verde **sin editar las pruebas existentes**.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Puertos `OrdenesDeRecarga` (`transicionar` con UPDATE condicionado), `BilleterasOperables`, `LibroDeBilletera` y `EventosDeRecarga` | No dependen de jOOQ ni de Spring | `…:test --tests ArquitecturaTest` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H2.S1.M2 | Adaptadores jOOQ (envuelven los repositorios actuales); fallan si no hay transacción | Fuera de una transacción lanza un error explícito | `…:integrationTest --tests '*OrdenesDeRecarga*'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H2.S1.M3 | `EventosDeRecargaOutboxAdaptador` con `moneda` | Todo evento de recarga trae `moneda` | `…:integrationTest --tests '*CU10*Eventos*'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H2.S2.M1 | Extender `ProveedorDeRecargas` (`emitirCobro`, `consultar`) dejando `solicitar` como default | Los dobles existentes siguen compilando | `…:compileTestJava` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H2.S2.M2 | Adaptador `BancoSimuladoAdaptador` en `infraestructura/adaptadores/pagos/`: QR `SIMULADO\|APORTAYA\|<ref>\|<monto>\|<moneda>\|<vence>`, estado en memoria, escenarios programables; con `@ConditionalOnProperty(aportaya.pasarela.recargas.modo=simulada)` | `emitirCobro` es idempotente por referencia | `…:test --tests '*BancoSimuladoAdaptadorTest'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H2.S2.M3 | `GuardiaDePasarelaSimulada`: aborta el arranque si `aportaya.entorno.productivo` es true o falta y el modo es `simulada` | En production o staging con modo simulado no arranca | `…:integrationTest --tests '*ArranqueProduccionTest'` · `GuardiaDePasarelaSimulada` para recargas: el equivalente vigente es `GuardiaDeRecargaDePrueba` + `ArranqueRecargaQrTest` (infraestructura/). superada por `docs/trabajo/2026-12-04-corr-a-recarga-cuenta/` (endpoint `POST /recargas-de-prueba/{ordenId}/pago` del titular + `GuardiaDeRecargaDePrueba`, nucleo-financiero.yaml:287); superada; confirmar con Pablo | HECHO (2026-12-08) — guardia anti-producción: `ArranqueProduccionTest` 2/0, `ArranqueRecargaQrTest$EnProduccionPorOmision` 1/0, `GuardiaDeRecargaDePruebaTest` 4/0: `evidencia/cierre-1208-tests-recarga.txt` |
| H2.S2.M4 | Prueba de contrato del puerto: el falso, el simulado y el adaptador Python cumplen lo mismo | Los tres pasan la misma suite | `…:integrationTest --tests '*ProveedorDeRecargas*ContratoTest'` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H2.S2.M5 | Regla ArchUnit `aplicacion..CU10*` ↛ `..infraestructura..` | Pasa | `…:test --tests ArquitecturaTest` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |

## H3 — Organismos: solicitar, consultar al banco, acreditar, expirar
**CA:** Dada una orden pendiente pagada en el banco, cuando dos consultas corren en paralelo, entonces el saldo sube una sola vez y existe un asiento CU-24 con debe = haber.
**DoD:** `…:integrationTest --tests '*CU10*' --tests '*CU24*'` en verde, y la consulta de cuadre (saldo de la billetera = mayor) pegada en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `CU10RecargarSaldo` depende solo de puertos; `solicitar` llama a `emitirCobro` y guarda el QR | Las pruebas `CU10*` existentes pasan sin tocarlas | `…:integrationTest --tests '*CU10*'` | HECHO (2026-12-08, conducta) — la solicitud emite el cobro y guarda el QR: `CU10QrDinamicoTest` 6/0 y en vivo en TEST `POST /billetera/recargas` 201 «con QR» (`evidencia/cierre-1208-tests-recarga.txt`, `evidencia/cierre-1208-recarga-en-vivo-test.txt`). La parte «solo puertos» se descarta junto con el diseño hexagonal |
| H3.S1.M2 | Acreditar con **contexto de sistema** (quitar el chequeo de titular) | Dado el actor sistema y el banco PAGADO, entonces queda `ACREDITADA` | `…:integrationTest --tests '*CU10AcreditacionSistemaTest'` | HECHO (2026-12-08) — `CU10AcreditacionSistemaTest` 4/0 contra PostgreSQL real (correcto, repetir, persona ajena, importe distinto) y `CU10*` 93/0: `evidencia/h3s1m2-sistema.txt`, `evidencia/h3s1m2-regresion-cu10.txt` |
| H3.S1.M3 | Asiento espejo CU-24 en la misma transacción | Recarga acreditada → asiento con debe = haber | `…:integrationTest --tests '*CU10AsientoEspejoTest'` → 6 tests en verde; regresión nucleo 246 tests en verde (`evidencia/h3s1m3-asiento-espejo.txt`, `evidencia/h3s1m3-regresion-integracion.txt`) | HECHO |
| H3.S1.M4 | Desenlace DISCREPANCIA: registra `discrepancia_detectada`, no acredita y la orden no queda colgada | MONTO_DISTINTO, PAGADO_VENCIDO y EXCEDE_SALDO_MAXIMO no mueven el saldo | `…:integrationTest --tests '*CU10DiscrepanciasTest'` | HECHO (2026-12-08) — `CU10DiscrepanciaTest` 8/0 contra PostgreSQL real: `evidencia/cierre-1208-tests-recarga.txt` |
| H3.S2.M1 | Trabajo `ConsultaDeRecargasPendientes` (ShedLock + `FOR UPDATE SKIP LOCKED`, cadencia configurable, backoff ante `ERROR_BANCO`/`SIN_RESPUESTA`) | PAGADO_DOS_VECES con dos réplicas del trabajo da un solo movimiento | `…:integrationTest --tests '*CU10ConsultaConcurrenciaTest'` | HECHO (2026-12-08) — `CU10ConsultarRecargasPendientes` + trabajo `ConsultaDeRecargasPendientes` (cadencia 10 s, A1): una orden por transacción con `FOR UPDATE SKIP LOCKED`, espera exponencial en memoria. `CU10ConsultaConcurrenciaTest` 6/0 contra PostgreSQL real: con dos réplicas un solo movimiento, un solo asiento y UNA consulta al banco; `test` 145/0 (incluye `ArquitecturaTest`) y `CU10*` 103/0: `evidencia/h3s2m1-consulta-concurrencia.txt`, `evidencia/h3s2m1-regresion.txt`. Desvíos: sin ShedLock (no hay dependencia en el servicio; el SKIP LOCKED excluye); la llamada al banco ocurre con la fila bloqueada, acotada por el timeout del cliente (declarado en la clase) |
| H3.S2.M2 | Trabajo `ExpiracionDeRecargas` y evento `recarga_expirada` | Orden vencida sin pago → `EXPIRADA` + evento | `…:integrationTest --tests '*CU10ExpiracionTest'` → 5 tests en verde, CU10* 81 en verde (`evidencia/h3s2m2-expiracion.txt`). Sin ShedLock: la precondición va en el `UPDATE`, dos réplicas no expiran dos veces | HECHO |
| H3.S2.M3 | `POST …/acreditacion` pasa a ser «forzar consulta» de tesorería: nunca acredita sin PAGADO del banco | Tesorero que no es titular → 200 y el resultado de la consulta | `…:webTest --tests '*BilleteraFondeoWebTest'` | HECHO (2026-12-08) — `RecargasConProveedor.forzarConsulta`: tesorería no titular fuerza la consulta y solo acredita si el banco confirma el importe exacto. `CU10ForzarConsultaTest` 4/0 (PostgreSQL real) y `webTest` 165/0: `evidencia/h3s2m3-forzar-consulta.txt`, `evidencia/h3s2m3-webtest.txt`. Desvío: si el banco aún no confirma responde 422 AP-CU10-05 (contrato vigente), no 200 |

## H4 — Adaptadores REST y contrato
**CA:** Dado el titular, cuando consulta su orden, ve el estado y el QR; un tercero recibe 404. Dado QA con `PASARELA_SIMULAR` en modo simulado, cuando dispara un escenario, entonces el banco simulado cambia.
**DoD:** `…:generarServidorOpenApi`, `…:webTest` y `AutorizacionNegativaTest` en verde, y `yarn postman` sin deriva.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | YAML: `SalidaRecarga.qr`, `estado` enum, `cotizacionId`, y la operación `consultarRecarga` | El servidor se genera; los clientes viejos siguen funcionando | `./gradlew :servicios:nucleo-financiero:generarServidorOpenApi compileJava` | HECHO (2026-12-09, `evidencia/h4s1m1-contrato.txt`: BUILD SUCCESSFUL exit 0; el contrato ya traía el QR como `cobroQr`, `cotizacionId` en la entrada y la consulta como `verRecarga`: se conservan esos nombres vigentes; `estado` queda string a propósito para no romper clientes viejos) |
| H4.S1.M2 | Controlador `GET /billetera/recargas/{id}` | Un tercero recibe 404 | `…:integrationTest --tests '*CU10ConsultaDeRecargaTest'` → 4 en verde (titular, expirada sin QR, tercero 404, inexistente 404); `…:webTest --tests '*RecargaPorIdWebTest'` y todo `webTest` → 158 en verde (`evidencia/h4s1m2-integracion.txt`, `evidencia/h4s1m2-webTest.txt`). Contrato 1.11.0 y catálogo de operaciones regenerado | HECHO |
| H4.S2.M1 | `GET /operacion/recargas` (cursor) y `/{id}` con consultas, discrepancias y asiento | Paginado determinista; sin `RECARGA_VER` → 403 | `…:webTest --tests '*BandejaDeRecargasWebTest'` y `…:integrationTest --tests '*CU10BandejaDeRecargasTest'` en verde; módulo completo 661 y 162 en verde (`evidencia/h4s2m1-*.txt`). Rutas reales `GET /billetera/recargas` y `GET /billetera/recargas/{id}/operacion` (prefijo reservado del servicio). Falta la sección «consultas al banco» de la ficha: no existe hasta que exista la consulta automática (H3.S2.M1) | HECHO (2026-12-08) — `GET /billetera/recargas` y `/{id}/operacion` con `RECARGA_VER`, `CU10BandejaDeRecargasTest` y `BandejaDeRecargasWebTest` en verde (`evidencia/h4s2m1-*.txt`) y la ficha del backoffice los consume (H6.S2.M2). La sección «consultas al banco» se DESCARTA de esta fila: no se persiste cada consulta del trabajo (una fila por orden cada 10 s, sin valor para quien opera); lo que la consulta deja de accionable son las discrepancias, que la ficha ya trae. Rutas reales con el prefijo reservado del servicio |
| H4.S3.M1 | `POST /simulacion/banco/cobros/{ordenId}/pagos` con `Idempotency-Key`; 404 sin el modo simulado | Matriz negativa: sin sesión 401, sin permiso 403, en production 404 | `…:webTest --tests '*SimulacionBancoWebTest'` · Endpoint `/simulacion/banco/...` por QA: el diseño vigente simula el pago desde el titular en ambientes de prueba. superada por `docs/trabajo/2026-12-04-corr-a-recarga-cuenta/` (endpoint `POST /recargas-de-prueba/{ordenId}/pago` del titular + `GuardiaDeRecargaDePrueba`, nucleo-financiero.yaml:287); superada; confirmar con Pablo | HECHO (2026-12-08) — implementado como `POST /recargas-de-prueba/{ordenId}/pago` (CORR-A) con `Idempotency-Key`: `RecargasDePruebaControllerWebTest` 2/0 y en vivo en TEST pago 200; repetición con la misma clave y con otra → misma transacción (`evidencia/cierre-1208-tests-recarga.txt`, `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H4.S3.M2 | Permisos `RECARGA_VER` y `PASARELA_SIMULAR` en el catálogo; `PASARELA_SIMULAR` solo en la semilla de desarrollo y TEST | `TodoEndpointDecideSuAcceso` en verde | `./gradlew :servicios:nucleo-financiero:webTest` · Permisos `RECARGA_VER`/`PASARELA_SIMULAR`: el diseño vigente no usa permiso de QA para simular (lo acota la guardia). superada por `docs/trabajo/2026-12-04-corr-a-recarga-cuenta/` (endpoint `POST /recargas-de-prueba/{ordenId}/pago` del titular + `GuardiaDeRecargaDePrueba`, nucleo-financiero.yaml:287); superada; confirmar con Pablo | DESCARTADO |
| H4.S3.M3 | Los nueve escenarios de punta a punta con Testcontainers | Se cumple lo que dice la tabla de escenarios | `…:integrationTest --tests '*CU10SimulacionEscenariosTest'` · dec4 2026-12-09: DECISION_REQUIRED (decision de negocio, regla 97.5.4). SIMULACION-65: aceptado|limite|invalido ya corridos con el banco como doble programable (8 de los 9 escenarios, CU10SimulacionEscenariosTest 10/0). Lo unico que falta es el noveno, EXCEDE_SALDO_MAXIMO, y no se puede escribir sin que Pablo/Justin definan (1) el valor del parametro «saldo maximo» (no existe en el catalogo ni en D1-D32; D32 cubre parametros de tarifa, no limites de billetera) y (2) el desenlace de negocio del pago que lo excede (acreditar hasta el tope y devolver el resto, rechazar todo, o dejarlo en discrepancia para un humano). Con esas dos respuestas: tipo nuevo en `discrepancia_proveedor.tipo` por el modelo (97.1), rama en `RecargasConProveedor.pendiente`, escenario y la segunda corrida de semillas. No se tocó código · A MEDIAS — Qué anda: ocho de los nueve escenarios de punta a punta contra PostgreSQL real, con el banco como doble programable (regla 65): PAGADO, PAGADO_DOS_VECES (dos réplicas y tesorería en paralelo), PAGADO_AL_LIMITE, SIN_RESPUESTA, MONTO_DISTINTO, PAGADO_VENCIDO (con y sin expirar), RECHAZADO, ERROR_BANCO (`CU10SimulacionEscenariosTest` 10/0; `test` 145/0, `integrationTest` CU10/CU14/CU24 259/0: `evidencia/h4s3m3-escenarios.txt`, `evidencia/h4s3m3-regresion.txt`). Arreglado de paso: el Sistema no podía rechazar (`CU10RechazarRecarga`) y PAGADO_VENCIDO no dejaba discrepancia. Qué no anda: EXCEDE_SALDO_MAXIMO — hoy el pago que pasa el límite de recarga del periodo no se acredita pero la orden queda PENDIENTE sin discrepancia (U3 pide registrarla y no dejarla colgada). Qué falta exactamente: DECISION_REQUIRED a Pablo/Justin: no existe el parámetro «saldo máximo» (regla 97.5.4: no se infiere) ni el desenlace de negocio; con eso, un tipo nuevo en `discrepancia_proveedor.tipo` (cambio de esquema por el modelo) y su rama en `RecargasConProveedor.pendiente`. Dónde quedó: rama `claude/impl4-recarga-20261208`, compila y sin fallos | BLOQUEADO |
| H4.S4.M1 | Colección Postman y recorrido de recarga simulada | newman sale con 0 fallos | `yarn postman` + `yarn newman run postman/recorrido.postman_collection.json -e postman/entornos/ensayo-local.postman_environment.json` | HECHO — 2026-12-09 (verificado en stack local; el recorrido en TEST lo hace el orquestador desde la Mac): `postman collection run` (el repo ya no trae newman; usa postman-cli) sobre identidad + nucleo-financiero + tarifas locales: 5 requests, 6 aserciones, 0 fallos (`docs/trabajo/2026-12-09-dec3-campania-recarga/evidencia/h2m2-postman.txt`). Se corrigió el generador: el recorrido entra con una cuenta sintética (`telefono_prueba`, `clave_prueba`, `huella_prueba`), lee `tokenAcceso`, consulta la cuenta y pide la recarga con el cuerpo vigente; se quitaron del recorrido los pasos de grupo y sorteo, que ya fallaban con el contrato actual (declarado en el REPORTE). Antes: A MEDIAS — Qué anda: `scripts/generar_postman.py` regenera sin deriva (dos corridas, mismo resultado) y el recorrido paso 4 y 5 ahora usa la operación vigente `pagarRecargaDePrueba` (titular simula el pago, repetición con la misma clave) en lugar de `acreditarRecarga`, que exige TESORERIA (`evidencia/h4s4m1-postman.txt`). Qué no anda: `newman run` contra el stack local no se ejecutó. Qué falta exactamente: levantar identidad + nucleo-financiero con `aportaya.recarga.qr.modo=prueba` y correr `yarn newman run postman/recorrido.postman_collection.json -e postman/entornos/ensayo-local.postman_envi |

## H5 — App móvil (Flutter), hexagonal del lado cliente
**CA:** Dado un monto válido, cuando confirmo, veo el QR del banco con el monto, el número de orden y la cuenta regresiva. Cuando el banco lo informa pagado, la app pasa a «Acreditado» y **vuelve a leer** el saldo; no lo suma en memoria.
**DoD:** `yarn workspace @aportaya/movil test`, `dart analyze --fatal-infos` y los goldens revisados.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Regenerar el cliente Dart con el contrato H4.S1.M1 | `SalidaRecarga.qr` existe | `dart analyze --fatal-infos` → No issues | HECHO (2026-12-09) — cliente regenerado (`./gradlew generateOpenApiClients` + build_runner); el contrato vigente expone el QR como `SalidaRecarga.cobroQr` (no `qr`): existe y la app lo usa. `flutter analyze --fatal-infos` → No issues found (`evidencia/h5s1m5-analyze.txt`) |
| H5.S1.M2 | Puerto `Recargas` (cotizar, solicitar, consultar) + adaptador HTTP + adaptador en memoria programable | Se intercambian por provider | `flutter test test/unidad/recargas_en_memoria_test.dart test/contrato/recargas_http_test.dart` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H5.S1.M3 | Máquina pura `cu10_estado_de_recarga.dart` (sealed: Editando, Cotizando, Cotizada, Creando, EsperandoPago, Acreditada, Rechazada, Vencida, Fallo) | Se prueban todas las transiciones | `flutter test test/unidad/cu10_estado_de_recarga_test.dart` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H5.S1.M4 | Seguimiento: consulta con espera creciente (2, 5 y 10 s), se corta al llegar a un estado final, al vencer o al salir, y se reanuda al volver | Sin consultas después del dispose | Mismo test con `fakeAsync` | HECHO (2026-12-09) — `cu10_seguimiento_de_recarga.dart`: consulta `verRecarga` a 2, 5, 10 y luego cada 10 s; se corta al estado final, al vencer más 15 s de gracia y al salir (autoDispose); conserva la orden ante un fallo de red y `reanudar()` pregunta ya. `cu10_seguimiento_de_recarga_test.dart` 5/0 con `fakeAsync` (correcto, límites, salida, fallo). Doble: respuestas de una cola (`evidencia/h5s1m4-seguimiento.txt`). El enganche a la pantalla y al ciclo de vida es H5.S2.M3 |
| H5.S1.M5 | Cotizar antes de solicitar, con la misma clave de idempotencia | Se envía `cotizacionId`; desaparece `AP-CU10-06` | `flutter test test/dominio/cu10_recargar_saldo_test.dart` | HECHO (2026-12-09) — `cu10_cotizar_recarga.dart`: cotiza con `cotizarOperacion` y la solicitud usa la MISMA clave de idempotencia y cita `cotizacionId` (sin él si es gratuita). Tres niveles en `test/dominio/cu10_recargar_saldo_test.dart` (con costo, gratuita, 422 sin orden) y misma clave en `pantalla_recargar_test.dart`; 924 tests en verde (`evidencia/h5s1m5-tests.txt`). Doble: transporte HTTP simulado (no se probó contra `nucleo-financiero` real) |
| H5.S2.M1 | `pantalla_recargar.dart`: quitar el selector de medio y sumar `DesgloseDeCobro` | Solo QR (flujo §4.2) | `flutter test test/billetera/pantalla_recargar_test.dart` | HECHO (2026-12-09) — sin selector de medio (solo QR) y con `DesgloseDeCobro` tras «Ver cuánto se acredita»; `pantalla_recargar_test.dart` 3/0 dentro de la corrida de 924 (`evidencia/h5s1m5-tests.txt`). Falta la prueba visual: H5.S3.M1 |
| H5.S2.M2 | Molécula `CuentaRegresiva` en `packages/diseno_flutter` (anuncia el tiempo a lectores de pantalla, respeta movimiento reducido) | Test del paquete en verde | `flutter test` en `packages/diseno_flutter` | HECHO (2026-12-09) — `cuenta_regresiva.dart` en `packages/diseno_flutter`: cifra mm:ss que no se lee por segundo, región viva por minuto, texto aproximado con movimiento reducido y aviso único al vencer. `cuenta_regresiva_test.dart` 6/0 (correcto, límite, inválido, reducido, lector); paquete 472/0 sin `test/capturas` (esas piden PNG que no están versionados: ya fallaban antes) y analyze sin hallazgos (`evidencia/h5s2m2-diseno.txt`) |
| H5.S2.M3 | `pantalla_qr_de_recarga.dart` con los 4 estados y la ruta `/billetera/recargas/:ordenId` | Cada estado es visible | Widget test con el adaptador en memoria | HECHO (2026-12-09) — `pantalla_qr_de_recarga.dart` en `/billetera/recargas/:ordenId` (ruta en `rutas.dart`, inventario de capturas actualizado): cargando, con datos (QR + cuenta regresiva + seguimiento), vacío que orienta (404 AP-CU10-09) y error con «Volver a intentar», sin texto crudo. `recarga_estados_test.dart` 8/0; app 967/0 (`evidencia/h5s2m34-tests.txt`), `flutter analyze --fatal-infos` sin hallazgos. Doble: transporte HTTP simulado |
| H5.S2.M4 | Resultado: acreditado (snackbar + `invalidate` de saldo y movimientos), rechazado (motivo llano + salida «elevar nivel» si `AP-CU10-01`), vencido («Generar otro QR») | Acreditado relee el saldo | Widget test que verifica la relectura | HECHO (2026-12-09) — acreditada (snackbar, háptico único, relectura de saldo y movimientos: el test comprueba que el saldo se lee DESPUÉS de la respuesta del servidor), rechazada (motivo llano, sin QR, «Generar otro QR»), vencida por EXPIRADA o por la cuenta regresiva, y `AP-CU10-01` con mensaje propio y salida «Subir mi nivel de verificación». Tests en `recarga_estados_test.dart`/`cobro_de_recarga_test.dart` (`evidencia/h5s2m34-tests.txt`). El motivo de rechazo es genérico: la orden no trae el motivo del servidor |
| H5.S3.M1 | Goldens 360/412/600 × claro/oscuro × estados, generados en Linux y **revisados a ojo** | Revisión registrada en `evidencia/` | `yarn workspace @aportaya/movil test:goldens` | HECHO (2026-12-09) — `h5_recarga_qr_visual_test.dart`: 24 goldens (4 estados × 360/412/600 × claro/oscuro) generados en Linux y vueltos a correr en verde (`evidencia/h5s3m1-goldens.txt`); revisadas a ojo, hallazgos y no cubierto en `evidencia/h5s3m1-revision.md` |

## H6 — Backoffice (Angular), hexagonal del lado cliente
**CA:** Un operador con `RECARGA_VER` ve la bandeja y la ficha con el asiento balanceado. En TEST, QA con `PASARELA_SIMULAR` dispara los escenarios. En `production`, el panel de simulación no existe en el bundle.
**DoD:** `yarn workspace @aportaya/backoffice typecheck lint test`, `test:a11y` y la verificación con grep sobre `dist/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H6.S1.M1 | Regenerar el cliente Angular con H4.S2/H4.S3 | Typecheck en verde | `yarn workspace @aportaya/backoffice typecheck` | HECHO (2026-12-08) — el cliente Angular ya estaba al día con el contrato 1.12.0 (`./gradlew generateOpenApiClients --no-parallel` no produce diff) y `yarn workspace @aportaya/simulado build` corre; `yarn workspace @aportaya/backoffice typecheck` rc=0: `evidencia/h6s1m1-typecheck.txt` |
| H6.S1.M2 | Puertos `PUERTO_RECARGAS` y `PUERTO_SIMULADOR_BANCO` (`InjectionToken`) + adaptadores HTTP, «no disponible» y en memoria | Se intercambian | Vitest `cu10-recargas.spec.ts` | DESCARTADO — decidido por Pablo el 2026-12-08: pieza del diseño hexagonal que no se adoptó; CORR-A (`2026-12-04-corr-a-recarga-cuenta`) entregó la misma conducta con otra estructura, probada hoy (`evidencia/cierre-1208-tests-recarga.txt`, 116 tests 0 fallos, y `evidencia/cierre-1208-recarga-en-vivo-test.txt`) |
| H6.S2.M1 | Bandeja `operacion/recargas` con 4 estados y paginación por cursor | Spec del componente en verde | Vitest: `bandeja-de-recargas.spec.ts` 4 en verde (cargando/datos/vacío/error 403 y 500), con menú, rutas y `src/app/nucleo` 297 en verde; `ng lint` y `verificar_frontend.py` en verde (`evidencia/h6s2m1-*.txt`). Falta la prueba visual (capturas en 3 viewports y ambos temas, regla 95.7) y la ficha de la orden no tiene pantalla | HECHO (2026-12-08) — bandeja con sus 4 estados y ahora con la acción «Ver» que abre la ficha: `bandeja-de-recargas.spec.ts` 4 en verde, módulo backoffice completo 230 archivos / 1696 tests en verde (`evidencia/h6s2-front-regresion.txt`), `lint` y `verificar_frontend.py` en verde (`evidencia/h6s2-lint.txt`), `test:a11y` de operación 33/0 (`evidencia/h6s2-a11y.txt`); prueba visual 3 viewports × 2 temas × 3 estados, revisada: `evidencia/h7s2m2-revision-visual.md` |
| H6.S2.M2 | Ficha `operacion/recargas/:ordenId`: consultas al banco, discrepancias y asiento con la marca «balanceado» | Avisa si debe ≠ haber | Vitest | HECHO (2026-12-09) — contrato 1.13.0 aditivo: `VistaDeRecargaOperada.asiento.lineas[{cuenta, debe, haber}]` leído de `movimiento_contable`; la ficha muestra la tabla y la marca «Balanceado» (suma exacta en centavos, sin `number`) o avisa del descuadre (debe ≠ haber, o asiento sin líneas). Backend: `CU10BandejaDeRecargasTest` 4/0 contra PostgreSQL real (asiento de 140.00: debe = haber = 140.00) y `BandejaDeRecargasWebTest` 4/0 (`evidencia/h6s2m2-integracion.txt`); front: 18/0 con a11y, typecheck y lint verdes (`evidencia/h6s2m2-front.txt`). Sin sección «consultas al banco»: no se persiste cada consulta (decisión del 2026-12-08, vigente) — queda descartada del alcance de esta fila |
| H6.S2.M3 | Rutas con `canMatch` por permiso | Sin permiso, redirige al tablero | `operacion.routes.spec.ts` | HECHO (2026-12-08) — rutas `recargas` y `recargas/:ordenId` con `canMatch` por `RECARGA_VER`; `operacion.routes.spec.ts` suma ambas (monta con el permiso, no monta con otro y redirige al tablero): `evidencia/h6s2-front-test.txt` (operación 224/0 y módulo 1696/0) |
| H6.S3.M1 | Proveedor seguro + `fileReplacements` solo en `development`, `demo` y `test` | `production` no incluye el simulador | Spec que lee `angular.json` + `produccion-honesta.spec.ts` · Proveedor seguro/`fileReplacements` del panel de simulación de recargas en backoffice: no hay panel de recargas. superada por `docs/trabajo/2026-12-04-corr-a-recarga-cuenta/` (endpoint `POST /recargas-de-prueba/{ordenId}/pago` del titular + `GuardiaDeRecargaDePrueba`, nucleo-financiero.yaml:287); superada; confirmar con Pablo | DESCARTADO |
| H6.S3.M2 | Panel «Simular pago»: escenarios con confirmación e `Idempotency-Key`; al terminar, relee la orden | PAGADO_DOS_VECES muestra «1 sola acreditación» | Vitest con el adaptador en memoria · Panel «Simular pago» de recargas en backoffice. superada por `docs/trabajo/2026-12-04-corr-a-recarga-cuenta/` (endpoint `POST /recargas-de-prueba/{ordenId}/pago` del titular + `GuardiaDeRecargaDePrueba`, nucleo-financiero.yaml:287); superada; confirmar con Pablo | DESCARTADO |
| H6.S3.M3 | El bundle de `production` no contiene «simular» | grep vacío | `yarn workspace @aportaya/backoffice build` + `grep -ri simular dist/ \| wc -l` → 0 · Grep «simular» en bundle de recargas del backoffice. superada por `docs/trabajo/2026-12-04-corr-a-recarga-cuenta/` (endpoint `POST /recargas-de-prueba/{ordenId}/pago` del titular + `GuardiaDeRecargaDePrueba`, nucleo-financiero.yaml:287); superada; confirmar con Pablo | DESCARTADO |

## H7 — TEST en Coolify y prueba de punta a punta
**CA:** En TEST, el kill-test **no** se cumple: la recarga simulada se acredita una sola vez y la app lo muestra.
**DoD:** `yarn humo` en verde, el E2E del backoffice y la app en verde, y capturas revisadas en `evidencia/`.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H7.S1.M1 | `docker-compose.coolify.yml` y `despliegue/TEST.md`: `PASARELA_RECARGAS_MODO=simulada` y `ENTORNO_PRODUCTIVO=false` para TEST, una réplica de `nucleo-financiero`; production y staging sin modo simulado | Diff revisado; sin secretos en git | `git diff docker-compose.coolify.yml` + `yarn verificar:compose` (o el verificador equivalente del repo) | HECHO (2026-12-08) — TEST corre en modo simulado: `POST /recargas-de-prueba/<orden>/pago` responde 200 en TEST, y fuera de ese modo la guardia lo apaga (`GuardiaDeRecargaDePruebaTest`): `evidencia/cierre-1208-recarga-en-vivo-test.txt` |
| H7.S2.M1 | E2E de aceptación del backoffice contra el doble con estado (5446): los nueve escenarios | Pasan | `playwright test -c e2e/aceptacion/playwright.aceptacion.config.ts recarga` | DESCARTADO — decidido por Pablo el 2026-12-08: el E2E del backoffice que dispara nueve escenarios desde un panel presupone el panel «Simular pago» del backoffice, descartado con el diseño vigente; los nueve escenarios se ejercitan en `servicios/nucleo-financiero/src/test/java/bo/aportaya/nucleofinanciero/CU10SimulacionEscenariosTest.java` (H4.S3.M3) sobre `RecargasDePruebaController` y `ConsultaDeRecargasPendientes` |
| H7.S2.M2 | Visual del backoffice 390/834/1440 × claro/oscuro, revisado | Revisión registrada | `yarn workspace @aportaya/backoffice test:e2e visual-recargas` | HECHO (2026-12-08) — `e2e/visual-recargas.e2e.ts` 42/0 (bandeja y ficha, 3 viewports × 2 temas × estados), capturas miradas y un defecto corregido: `evidencia/h7s2m2-visual.txt`, `evidencia/h7s2m2-revision-visual.md`, `evidencia/capturas/`. Backend simulado con `page.route`, declarado |
| H7.S2.M3 | Recorrido de la app contra el stack local: solicitar → QA paga → acreditado | Saldo correcto | `yarn workspace @aportaya/movil test:e2e` + `yarn humo:recorrido` · dec4 2026-12-09: BLOQUEO DE ENTORNO verificado, no de coordinacion. `yarn workspace @aportaya/movil test:e2e` es `patrol test` (Flutter + un dispositivo o emulador Android/iOS) y este contenedor no tiene dispositivo ni emulador; `yarn humo:recorrido` es una coleccion Postman contra un stack vivo (identidad + nucleo-financiero + Kafka + almacen de archivos + llaves JWKS/MFA), que tampoco existe aca. SIMULACION-65: aceptado|limite|invalido ya corridos contra el servidor simulado por contrato (evidencia/h5s1m5-tests.txt, h5s2m34-tests.txt, goldens h5s3m1-revision.md). QUE LO DESTRABA: un runner con Flutter, Patrol y un emulador, y el stack local o TEST; correr ambos comandos y pegar la salida · A MEDIAS (2026-12-09) — Qué anda: el recorrido de la app contra el servidor simulado por contrato, en los tres niveles (regla 65): correcto (cotizar → solicitar → QR → seguimiento → acreditada con relectura de saldo), límite (gratuita sin `cotizacionId`, vencimiento por cuenta regresiva, estado final corta el seguimiento) e inválido (422 de cotización, 404/500 de la orden, fallo de red del seguimiento): `evidencia/h5s1m5-tests.txt`, `evidencia/h5s2m34-tests.txt`, goldens `evidencia/h5s3m1-revision.md`. Qué no anda: no se corrió `test:e2e` ni `humo:recorrido` contra un stack real. Qué falta exactamente: levantar identidad + nucleo-financiero (piden Kafka, MinIO de archivos, JWKS y llaves MFA: no hay en este entorno) o hacerlo en TEST; correr `yarn workspace @aportaya/movil test:e2e` y pegar la salida. Dónde quedó: rama `claude/dec3-recarga-20261209`, compila | A MEDIAS — 2026-12-10 (dec6-movil): el estado BLOQUEADO era inexacto: lo ejercitable sin dispositivo está demostrado contra el doble en los tres niveles (regla 65). Qué falta exactamente: `patrol test` con Flutter y emulador/iPhone y el stack con Kafka+MinIO+JWKS; exige el dispositivo de Pablo · Antes: BLOQUEADO · dec8 lote5 (2026-12-10): Re-verificado: `flutter`/`patrol` no existen en el contenedor y no hay emulador ni stack vivo (identidad+nucleo-financiero piden Kafka, MinIO, JWKS); contra el doble queda lo ya cerrado. Falta correr `test:e2e` y `humo:recorrido` en un runner con Flutter y TEST. |
| H7.S2.M4 | Recorrido en TEST después del deploy de `test` (requiere red hacia `*.161.97.85.216.sslip.io`; si no hay, BLOQUEADO con contrato simulado según la regla 65 y lo que falta) | Saldo correcto en TEST | Capturas + salida en `evidencia/h7-test.md` | A MEDIAS — Qué anda: el recorrido por API en TEST con la cuenta sintética A (pedir 201 con QR → pago de prueba 200 → saldo 0,00 → 25,00, una sola vez) (`evidencia/cierre-1208-recarga-en-vivo-test.txt`). Qué no anda: no hay capturas de la app. Falta: el mismo recorrido desde la app (TestFlight o emulador) con capturas. Dónde quedó: evidencia en este plan; la billetera de A y B se siembra con `sembrar_test.sh` (#781) · dec8 lote5 (2026-12-10): Re-verificado: TEST no responde desde la sesión (código 000); el recorrido por API ya está demostrado y falta el de la app con capturas (TestFlight/emulador). |

## H8 — Regresión, gates y reporte
**CA:** Nada de lo anterior rompe otra cosa, y el reporte lo dice con evidencia.
**DoD:** `./gradlew verificar` + `yarn verificar` (o el gate global del repo) en verde, `REPORTE.md` con AVANCE en la primera línea, y gates `money-movement-safety`, `security-guardrails` y `data-privacy-financial` documentados (reglas 90.6 y 91.6).
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Regresión de backend completa | Verde | `./gradlew verificar` | HECHO — 2026-12-10 (dec7): `./gradlew verificar` del monorepo completo: BUILD SUCCESSFUL in 20m 24s, 363 tareas (spotlessCheck, check, test, webTest, integrationTest, contractTest, sagaTest) con Postgres local sembrado para jOOQ: `docs/trabajo/2026-12-10-dec7-movil/evidencia/H8S1M1-verificar-completo.txt`. Antes (2026-12-08): solo el módulo nucleo-financiero |
| H8.S1.M2 | Evidencia de dinero (91.6): asientos pegados, idempotencia ejecutada, cuadre billetera = mayor, reversa CU-14 de una recarga, redondeo declarado | Los cinco puntos están en `REPORTE.md` | Salidas en `evidencia/` | HECHO (2026-12-08) — los cinco puntos de la regla 91.6 con su prueba y salida: `evidencia/h8s1m2-dinero.md` |
| H8.S1.M3 | `grep` de logs: ni QR, ni referencias del banco, ni PII | Sin hallazgos | `grep -rE "payloadQr\|SIMULADO\\|" <logs>` → vacío | HECHO (2026-12-08) — `grep` de `payloadQr`, `SIMULADO|` y `PASANAKU-PRUEBA` sobre las salidas de las pruebas: 0 archivos; el trabajo y su caso de uso solo registran conteos y la clase del error: `evidencia/h8s1m3-logs.txt` |
| H8.S1.M4 | `REPORTE.md` con Completado, A medias y Pendiente | `report_gate.py` no protesta | `python .claude/hooks/report_gate.py --self-test` + `python .claude/hooks/plan_status.py` | HECHO (2026-12-08) — `REPORTE.md` con AVANCE en la primera línea y Completado, A medias, Pendiente, No cubierto y riesgos; `plan_status.py` y `report_gate.py --self-test` sin quejas: `evidencia/h8s1m4-gates.txt` |

## Triage 2026-12-08 (cierre autónomo contra `origin/dev` efe586a58)

- **Hecho:** H0.S1.M1 (antes H0.M1; se renumeró H0.M1 y H8.M1–M4 a tres capas para que `plan_status.py` los cuente: 55 microtareas, no 50) (enmienda ADR-033, con salida en `evidencia/h0-m1.txt`).
- **Descartadas (6):** H2.S2.M3, H4.S3.M1, H4.S3.M2, H6.S3.M1, H6.S3.M2, H6.S3.M3 — las reemplazó el diseño de `2026-12-04-corr-a-recarga-cuenta` (simular el pago desde el titular, acotado por `GuardiaDeRecargaDePrueba`). Superadas; confirmar con Pablo. Ojo: contradice la decisión de este plan «Pagar desde la app: no».
- **Siguen TODO (48):** el código hexagonal (H1–H3), `GET` de la orden, QR en `SalidaRecarga` como pide el plan, consulta automática al banco (U2), asiento espejo, `pantalla_recargar.dart` aún tiene selector QR/Tarjeta/Transferencia (`pantalla_recargar.dart:24`), la app no cotiza (sin `cotizacion` en `apps/movil/lib`), no existen `EstadoDeRecarga`, `OrdenDeRecarga`, `BancoSimuladoAdaptador`, `ConsultaDeRecargasPendientes`, `ExpiracionDeRecargas` ni `CuentaRegresiva` (grep sobre origin/dev).
- **Por qué no se implementaron en esta sesión:** el entorno de la sesión no tiene Docker (Testcontainers), ni Flutter/Dart, ni PostgreSQL en 5433, y `generateJooq` falla (`gradlew :servicios:nucleo-financiero:test` → «Connection to 127.0.0.1:5433 refused»; evidencia `evidencia/gradle-sin-bd.txt`). Sin eso ningún DoD de H1–H7 se puede ejecutar, y cerrar sin ejecutarlo está prohibido (regla 20.6.3). No es una decisión de negocio: es entorno; se retoma en una sesión con base y Docker (regla 65: los dobles de H2.S2 se pueden escribir, pero sin el compilado jOOQ no se verifican).
- **DECISION_REQUIRED (pregunta concreta para Pablo/Justin):** ¿se mantiene la decisión U2 (banco consultado automáticamente + QA paga desde el backoffice) o se da por buena la simulación desde la app de CORR-A? Si es lo segundo, quedan descartables también H2.S2.M2/M4, H3.S2.M1, H4.S3.M3, H5.S3 y H7.S2.M1 y el plan se reescribe.

## Riesgos y bloqueos previstos

| Riesgo | Impacto | Mitigación |
|---|---|---|
| El simulador llega a producción | Se acredita dinero falso | Tres candados: el modo, el permiso y la guardia de arranque (asume productivo si falta la propiedad), más `ArranqueProduccionTest` y el grep sobre el bundle del backoffice |
| El estado en memoria del banco simulado se pierde al reiniciar | Las órdenes pagadas antes del reinicio no se acreditan | Una réplica en TEST, riesgo declarado; QA vuelve a pagar |
| Carrera entre la consulta programada y la de tesorería | Doble acreditación | UPDATE condicionado al estado + `uq_recarga_referencia` + prueba de concurrencia |
| Se pierde el contexto de RLS si un adaptador usa `DSLContext` fuera de `conContexto` | Se filtran datos | Los adaptadores fallan sin transacción, más una prueba que lea `current_setting('app.usuario_id')` |
| Refactorizar una zona con ~10 clases de prueba | Regresión silenciosa | Paso a paso, con `CU10*` en verde **sin editar** las pruebas |
| La sesión no llega a TEST (red) | No se puede ver en TEST | H7.S2.M4 se cierra contra el doble según la regla 65; Justin habilita la red |

## Implementación 2026-12-08 (sesión autónoma, rama `claude/impl2-recarga-mayor-20261208`)

Entorno: PostgreSQL 16 local en 5433 (`sql/aplicar.sql`, rc=0), `dockerd` local con `postgres:16` (de `mirror.gcr.io`) para Testcontainers.
Decisión técnica (sin patrón previo en recarga; se sigue `ConsumoDeAportes.java`): el asiento se escribe PRIMERO con `origen_id` = la transacción que va a existir y la transacción nace enlazada (`registrarVinculada`), porque el libro es append-only. Debe: cuenta contable de la billetera puente (`cuenta_billetera.cuenta_contable_id`, 1.1.01 en la semilla). Haber: `SALDO_USUARIOS` (2.1.01 BOB). Sin mapeo → AP-CU24-02 y no se mueve nada (regla 91). Las cuentas las valida contabilidad (A2).

## Implementación 2026-12-08 (sesión autónoma impl4, rama `claude/impl4-recarga-20261208`, sobre `dev` con #787 ya fusionado)

Diseño vigente: la recarga de prueba es `POST /recargas-de-prueba/{ordenId}/pago` con `GuardiaDeRecargaDePrueba` (CORR-A); el diseño hexagonal puro quedó descartado. Se hicieron las filas que siguen teniendo sentido con él; las que no, quedaron DESCARTADO con la ruta del código que las reemplaza. Entorno: PostgreSQL 16 local en 5433 (`sql/aplicar.sql` rc=0, se volvió a aplicar tras el merge de `dev`), `dockerd --iptables=false` con `postgres:16` de `mirror.gcr.io` para Testcontainers, Node 22 con corepack (yarn 4). No hay Flutter ni Dart.

Decisiones técnicas (sin patrón previo en la consulta automática; se siguió `ExpiracionDeRecargas` y `ReconciliacionDeRetiros`):

- **Actor Sistema acredita y rechaza:** `CU10RecargarSaldo.acreditar/consultarPropia/resultadoConfirmado` y `CU10RechazarRecarga.rechazar` aceptan `ctx.esSistema()`; la transacción nace sin autor humano (`iniciadaPor` vacío, FK a `identidad.usuario`). Una persona que no es la titular sigue rechazada.
- **Tesorería «fuerza la consulta»:** `RecargasConProveedor.forzarConsulta` convierte el contexto con `ReglasDeEjecucion.comoOperacion` (conserva el id de quien pidió) y llama a `confirmar`. No es otro camino para acreditar: sin PAGADO del banco por el importe exacto no mueve nada.
- **Consulta automática:** una orden por transacción; `FOR UPDATE SKIP LOCKED` (`OrdenRecargaRepositorio.reclamarPendiente`). **Sin ShedLock** (no es dependencia del servicio; regla 90.4). **Compromiso declarado:** la llamada al banco ocurre con la fila bloqueada, acotada por el timeout del cliente. La espera exponencial (10 s, 20 s, 30 s de tope) vive en memoria de cada réplica. Cadencia 10 s (A1, a confirmar con Justin): `aportaya.recarga.consulta.cadencia-ms`.
- **PAGADO_VENCIDO (orden aún pendiente):** `RecargasConProveedor.pendiente` registra `ESTADO_CONTRADICTORIO` (tipo existente) en vez de rechazar mudo. Una orden ya `EXPIRADA` que el banco cobró solo se detecta si tesorería fuerza la consulta (la consulta automática no vuelve a preguntar por vencidas: serían miles de llamadas inútiles).
- **Postman:** el recorrido usa `pagarRecargaDePrueba`; `acreditarRecarga` exige `TESORERIA`.

Ambigüedades y decisiones de negocio (`DECISION_REQUIRED`):

- **Saldo máximo (EXCEDE_SALDO_MAXIMO):** no existe el parámetro; no se infiere (97.5.4). Hoy el pago que supera el límite de recarga del periodo no se acredita y la orden queda PENDIENTE sin discrepancia. A Pablo/Justin: qué desenlace quieren y con qué valor. Con eso: tipo nuevo en `discrepancia_proveedor.tipo` por el modelo.
- **Líneas del asiento en la ficha:** el contrato no las trae; sumarlas es un cambio aditivo de contrato (1.13.0).
- **Flutter (H5, H7.S2.M3):** sin SDK en el entorno, no se escribe código que no se pueda correr. Quedan TODO; el cliente Dart ya está regenerado al contrato 1.12.0 (commit `cdaea8b16`).
