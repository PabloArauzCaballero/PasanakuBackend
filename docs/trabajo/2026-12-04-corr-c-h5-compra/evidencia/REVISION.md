# Revisión independiente — PR #604 «[CORR-C H5] Compra con retención en la tienda de aliados»

> **VEREDICTO: FAIL (1 hallazgo bloqueante, F1).** 11 microtareas re-ejecutadas: 10 PASS · 0 FAIL de DoD · 1 BLOCKED en local (`yarn lint`, la CI del PR lo cubre). El FAIL viene de la revisión adversarial (regla 91.3 / 90.1.4), no de un DoD en rojo.

- Fecha: 2026-12-04 · Rama revisada: `claude/corr-c-h5-compra` @ `962c5ed7a` · Base: `origin/dev`
- Revisora: sesión programada independiente. No escribió código de producto: el único archivo de código que tocó fue una prueba de reproducción temporal y cuatro mutantes, todos revertidos (`git status` limpio antes del commit de este archivo).
- Entorno: Java 21, Gradle 9.7.1, Docker 29.9.3 (`dockerd` levantado en la sesión), PostgreSQL 16 desde `mirror.gcr.io/library/postgres:16` (re-etiquetada `postgres:16`), Testcontainers con `TESTCONTAINERS_RYUK_DISABLED=true`, base de jOOQ en `127.0.0.1:5433` con `sql/aplicar.sql`. Flutter 3.44.8 instalado por git en el scratchpad. Datos de todas las pruebas: **sintéticos**.

## 1. DoD por microtarea

| ID | veredicto | tu comando | tu salida recortada | motivo |
|---|---|---|---|---|
| H5.S0.M1 | PASS | `python3 scripts/generar_ddl.py`; `git status --short`; `psql -f sql/aplicar.sql` en base limpia y luego sobre el `sql/` de `origin/dev`; `python3 scripts/verificar_boveda.py`; `ArranqueTest` de los dos servicios | `Sin pendientes a nivel de datos.` · árbol sin cambios · `DEV_EXIT=0 NUEVO_SOBRE_DEV_EXIT=0` · `ejecucion_pendiente\|NO\|false`, `stock_reservado\|NO\|0` · `TODO OK` · `ArranqueTest` verde | el DDL generado coincide con la fuente; la evolución sobre `dev` aplica; deriva verde |
| H5.S0.M2 | PASS | `./gradlew :servicios:{nucleo-financiero,publicidad}:{test,webTest,integrationTest}` (compila el código generado) | `BUILD SUCCESSFUL` en ambos | contratos núcleo 1.9.0 y publicidad 1.2.0 compilan y los usan los controladores |
| H5.S1.M1 | PASS | `./gradlew :servicios:publicidad:integrationTest --tests '*CU139*'` | `CU139CompraAAliadoTest tests="8" failures="0"` · `IDEMPOTENCIA \| comprarAAliado x2 misma clave -> compraId=bba08399-… / bba08399-… retenciones en nucleo=1` · `CAIDA \| … reintento misma clave -> RETENIDA, clave hacia nucleo identica` | mismo `compraId`, una retención; núcleo es un **doble declarado** (regla 65) |
| H5.S1.M2 | PASS | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*PagoAlAliado*'` | `CU13PagoAlAliadoTest tests="9" failures="0"` · `ASIENTO \| SUMA debitos=120.00 creditos=120.00` · `IDEMPOTENCIA \| pagarAlAliado x3 (2 claves) -> mismo transaccionId=05a36f19-… asientos=1` | un asiento cuadrado, contra base real |
| H5.S1.M3 | PASS (con F1 abajo) | mismos dos comandos | núcleo: `CARRERA \| vuelta 0 pago=PAGADA retencion=EJECUTADA asientos=1` / `vuelta 2 pago=AP-CU13-03 retencion=LIBERADA asientos=0`; publicidad: `CARRERA \| vuelta 4 confirmar=PAGADA liberacion=false final=PAGADA stock devuelto=0` / `vuelta 0 confirmar=LIBERADA liberacion=true … stock devuelto=1`; `EVENTO \| retencion_liberada x3 (2 con el mismo id) -> cerro=true/false/false stock_reservado=0` | confirmar vs vencer: gana exactamente uno, ambas ramas observadas, stock devuelto ≤ 1. **No cubre** la liberación manual del titular (F1) |
| H5.S1.M4 | PASS | `flutter test test/alianzas/ test/widget/tienda_en_la_barra_test.dart` (tras `generateOpenApiClients --no-parallel` + `generar-clientes.sh`); `flutter analyze lib/pantallas/alianzas lib/dominio/errores.dart test/alianzas` | `00:06 +18: All tests passed!` · `No issues found!` | 18/18; doble envío → 1 POST. Ver O2: la CI **no** corre `test/alianzas` |
| H5.S2.M1 | PASS | `cd clientes/dart/publicidad && dart analyze` | 0 líneas `error`, `2 issues found.` (no errores) | el cliente generado compila |
| H5.S2.M2 | PASS | `webTest` de los dos servicios + `CU139EntregaDeCompraTest` | `CompraAAliadoWebTest tests="9" failures="0"` · `PagoAlAliadoWebTest tests="4" failures="0"` · `CU139EntregaDeCompraTest tests="7" failures="0"` | 401 sin token, 403 rol insuficiente (operador de publicidad; participante/tesorería/otro servicio en núcleo), 404 BOLA otro participante y otro aliado, 400 campo no declarado |
| H5.S2.M3 | PASS | lectura + re-ejecución de §2 | ver §2 | los 11 puntos tienen salida o BLOCKED declarado; confirmé las salidas con corridas propias |
| H5.S3.M1 | PASS (Java, app) / BLOCKED (`yarn lint` local) | `./gradlew :servicios:nucleo-financiero:{test,webTest,integrationTest} --continue`; ídem publicidad; `yarn install` | núcleo `test 112 · webTest 134 · integrationTest 570 · 0 fallos 0 skipped`; publicidad `16 · 36 · 81 · 0 fallos 0 skipped`; `yarn`: `getaddrinfo ENOTFOUND repo.yarnpkg.com` | regresión verde; `yarn lint` lo cubre la CI (job «Frontend — Flutter y Angular» = success en `962c5ed7a`) |
| H5.S3.M2 | PASS | `gh api repos/PabloArauzCaballero/PasanakuBackend/pulls/604` | `"draft":true,"state":"open","base":"dev"` | draft, sin merge |

## 2. Controles obligatorios del encargo

| # | Control | veredicto | tu comando | tu salida recortada | motivo |
|---|---|---|---|---|---|
| 1a | 91.6.1 asientos debe = haber | PASS | integrationTest `*PagoAlAliado*` | `1 DEBITO USUARIO 120.00` / `2 CREDITO OBLIGACION_ALIADOS 116.67` / `3 CREDITO PLATAFORMA_INGRESOS 3.33` / `SUMA debitos=120.00 creditos=120.00` | cuadra con y sin comisión |
| 1b | 91.6.2 idempotencia (mismo `compraId`) | PASS | integrationTest `*CU139*`, `*PagoAlAliado*` | `compraId=bba08399-… / bba08399-…`; `pagarAlAliado x3 (2 claves) -> mismo transaccionId … asientos=1`; carrera simultánea → `IntegrityConstraintViolationException` (UNIQUE), que `FallaDeLaBase` traduce a 409 `AP-BD-01` | barreras en base: `UNIQUE(clave_idempotencia)`, `uq_tx_compra_aliado_origen` |
| 1c | 91.6.3 cuadre desde el mayor | PASS | ídem | `CUADRE \| persona=380.00 (esperado 380.00: 500 - 120) obligacion+=120.00 (esperado 120.00)` | consulta sobre `movimiento_billetera` |
| 1d | 91.6.4 contra-asiento de reversa | PASS | ídem | `contra-asiento … 1 CREDITO USUARIO 120.00 / 2 DEBITO OBLIGACION_ALIADOS 120.00 / SUMA 120.00=120.00` | el original queda intacto |
| 1e | 91.6.5 redondeo declarado | PASS | ídem + lectura de `CU13PagarAlAliado.repartir` | test «comisión con más de 2 decimales: Dinero no la construye» PASS | `alAliado = precio − comisión` exacto; comisión ≥ precio se rechaza |
| 2 | Autorización negativa (otro usuario, otro aliado = BOLA, rol insuficiente, sin token) | PASS | webTest + `CU139EntregaDeCompraTest` | ver H5.S2.M2 | — |
| 3 | Carrera confirmación vs liberación automática | PASS para el vencimiento · **FAIL F1** para la liberación manual | ver H5.S1.M3 y F1 | — | la marca `ejecucion_pendiente` solo la respeta el vencimiento |
| 4 | El organizador no es caja / sin comisión del organizador | PASS | `git diff origin/dev...HEAD -- '*.java' '*.yaml' '*.sql' \| grep '^+' \| grep -i organizador` | sin líneas fuera de comentarios «no aparece (RN-18)» | patas: persona → obligación con aliados (+ ingresos de plataforma si `tarifas` cobra); `@Permiso("PARTICIPANTE")` exige el rol exacto |
| 5a | Sin float/double (Java, Dart, SQL) | PASS | `git diff … -- '*.java' '*.dart' '*.sql' '*.yaml' \| grep '^+' \| grep -E 'double\|float\|…'` | 0 coincidencias | `BigDecimal`/`Dinero`, `NUMERIC(14,2)`+`CHAR(3)`, montos `String` en Dart |
| 5b | Ledger append-only | PASS | `AppendOnlyTest` (en la regresión de núcleo) | `svc_nucleo_financiero no puede UPDATE/DELETE nucleo_financiero.{transaccion,movimiento}_billetera` verde | el único `update()` nuevo es sobre `retencion_saldo` (estado, no libro) |
| 6 | Sin PII en logs | PASS | `git diff … -- '*.java' \| grep '^+' \| grep -E 'BITACORA\.\|log\.'` | `compra {} rechazada …`, `compra {} PAGO_FALLIDO …`, `retencion_liberada {} compra {} -> {}` | solo identificadores |
| 7a | Tests borrados / skip / aserciones debilitadas | PASS | `git diff origin/dev...HEAD -- '*Test*' '*test*'` | 1734+ / 6−; las 6 líneas borradas son de `tienda_test.dart`: el botón «Comprar» apagado pasa a habilitado (`onPressed isNotNull`, `motivoDeBloqueo isNull`) | cambio de requisito legítimo, la aserción no se debilita; 0 `@Disabled`/`skip` |
| 7b | Binarios de captura / secretos | PASS | `git diff --numstat … \| awk '$1=="-"'`; grep de secretos en líneas agregadas | vacío / vacío | — |
| 8 | Mutantes (idempotencia y BOLA) | PASS — 4/4 muertos, revertidos | ver §3 | — | — |
| — | 98.8.4 caída real del dependido, 98.8.5 traza cruzando servicios | BLOCKED (declarado por la entrega) | — | job CI «Punta a punta financiero» = `skipped` | requiere los servicios levantados juntos; lo destraba el ensayo en TEST |

## 3. Mutantes (aplicados con `sed`, revertidos con `git checkout`)

| Mutante | Cambio | Comando | Resultado |
|---|---|---|---|
| M1 idempotencia compra | `CU139ComprarAAliado`: `previa = compras.porClave(dsl, clave)` → `Optional.empty()` | `integrationTest --tests '*CU139CompraAAliado*'` | **ROJO** `8 tests completed, 4 failed` (misma clave dos veces, concurrencia, reintento tras caída, otra oferta) |
| M2 BOLA confirmar | `EntregaDeCompra.visibleParaElAliado`: `.filter(representa…)` → `.filter(c -> true)` | `integrationTest --tests '*CU139EntregaDeCompra*'` | **ROJO** `7 tests completed, 1 failed` («alguien ajeno … recibe 404 y nada cambia») |
| M3 BOLA cancelar | `EntregaDeCompra.cancelar`: `.filter(compradaPor == usuario)` → `.filter(x -> true)` | ídem | **ROJO** `7 tests completed, 2 failed` |
| M4 idempotencia pago (núcleo) | `CU13PagarAlAliado.pagar`: se quita `.or(() -> libro.porOrigen(…))` | `integrationTest --tests '*PagoAlAliado*'` | **ROJO** `11 tests completed, 1 failed` («otra clave sobre la misma retención … un solo asiento») |

Los cuatro: `revertido` + `git status` limpio.

## 4. Hallazgos

### F1 — FAIL (bloqueante): el titular puede liberar una retención `COMPRA_A_ALIADO` ya confirmada, y el aliado entrega sin cobrar

- **Qué pasa.** `ejecucion_pendiente` solo la mira el vencimiento (`RetencionRepositorio.vencerLasCaducadasDevolviendo`, `AND ejecucion_pendiente IS FALSE`). La ruta genérica `POST /billetera/retenciones/{id}/cierre` (`BilleteraController.cerrarRetencion`, `@Permiso("BILLETERA_OPERAR")` → `CU13RetenerSaldo.liberar` → `cerrarDentroDe`) solo exige ser titular y `estado = VIGENTE`: no mira el motivo ni la marca. Después, `pagarAlAliado` responde `AP-CU13-03`, publicidad cierra la compra `ENTREGA_CONFIRMADA → LIBERADA` (`alLiberarseLaRetencion` también acepta `ENTREGA_CONFIRMADA`) y la plata vuelve al comprador después de que el aliado entregó.
- **Reproducción** (prueba temporal `CU13RevisoraTitularLiberaMarcadaTest extends BaseDePagoAlAliado`, borrada después): `marcarEjecucionPendiente(retencion, SERVICIO_PUBLICIDAD)` → `retencionCU.liberar(retencion, contextoDe(usuario))` → `pagar(...)`.
  ```text
  $ ./gradlew :servicios:nucleo-financiero:integrationTest --tests '*RevisoraTitular*'   → EXIT=1
  REVISORA | titular libera retencion COMPRA_A_ALIADO marcada -> error=null estado=LIBERADA
  REVISORA | pago al aliado despues -> AP-CU13-03 asientos=0
      expected: "EJECUTADA"
       but was: "LIBERADA"
  ```
- **Explotabilidad hoy:** acotada. El comprador necesita el `retencionId`. Publicidad no lo devuelve (`Vista` sin retención) y no encontré un `GET` de núcleo que liste retenciones. Pero ocultar un UUID no es un control de autorización (regla 90.1.4 BFLA; 95.6.1). Además el titular puede liberar **antes** de la confirmación, con el mismo efecto que cancelar. Eso es aceptable, salvo en la ventana en que el aliado ya entregó.
- **Qué falta (sugerencia, no implementado):** que `cierre` rechace las retenciones `COMPRA_A_ALIADO` para quien no sea `SERVICIO_PUBLICIDAD` (la persona cancela por `publicidad`), o como mínimo `AND ejecucion_pendiente IS FALSE` en el `UPDATE` de `RetencionRepositorio.cerrar` cuando quien cierra no es el pago. Agregar el caso a `CU13PagoAlAliadoCarreraTest`.

### Observaciones (no bloquean por sí solas)

- **O1 — mensaje engañoso.** `CU13RetenerSaldo.exigirTitular` usa `AP-CU13-01` tanto para «billetera ajena/inexistente» como para saldo insuficiente. `BilleteraPorHttp.clasificar` mapea `AP-CU13-01` a `SALDO_INSUFICIENTE`, así que quien manda un `cuentaBilleteraId` ajeno ve «No te alcanza el saldo». No es fuga de datos: nada se retiene y la compra queda `RECHAZADA` con el stock devuelto. A-H5-2 («billetera **personal**») se cumple solo indirectamente, porque las cuentas `GRUPO` no tienen `usuario_id`: no hay un `tipo = 'USUARIO'` explícito.
- **O2 — hueco de CI (preexistente, la entrega lo sobre-afirma).** `apps/movil/package.json` `test:front` corre `test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion`, **no** `test/alianzas`, y `test:goldens` corre solo `test/goldens`. `compra_test.dart` (el DoD de H5.S1.M4) no lo ejecuta ningún job de CI. Lo re-ejecuté localmente: 18/18 PASS. Pero la frase del reporte «test:front y pruebas de la app en verde en CI» no cubre este test.
- **O3 — 98.8.4/98.8.5** siguen BLOCKED: no hubo servicios levantados juntos ni caída real de núcleo; el job «Punta a punta financiero» está `skipped`. Bien declarado por la entrega.

## 5. CI del PR (`962c5ed7a`)

`gh api repos/PabloArauzCaballero/PasanakuBackend/commits/962c5ed7a…/check-runs`: success en esquema, bóveda, contratos y clientes, formato, Trivy, dependencias y secretos, bootJar, Frontend — Flutter y Angular. `skipped`: Punta a punta financiero, OSV-Scanner. Seguían `in_progress` al cierre de esta revisión: Los cinco corredores, App — goldens (Linux), Release iOS, navegación en simulador iOS. No hay ningún check en rojo.

## No cubierto por esta revisión

- Integración real publicidad ↔ núcleo por HTTP y Kafka con los dos procesos levantados; caída real del contenedor de núcleo; traza `correlationId`.
- Capturas por viewport y tema de la hoja de compra (peldaño de la app: `VERIFIED_FUNCTIONAL_ONLY`).
- `yarn lint` local (sin yarn 4 en el contenedor); me apoyo en el job de CI.
- Mutantes sobre `exigirServicio` (rol de servicio en núcleo): los cubren solo los webTest de `@Permiso`, sin mutar.

## Ronda 2 — F1

- Fecha: 2026-12-04 · Revisora independiente (sesión programada) · Head revisado: `2df78424b` (fix de producto en `3a0f0b0f0`; `2df78424b` solo toca docs).
- Entorno: PostgreSQL 16 (`mirror.gcr.io`) en `--network host` puerto 5433 con `sql/aplicar.sql` para `generateJooq`; Testcontainers con `TESTCONTAINERS_RYUK_DISABLED=true`.
- **Veredicto global: FAIL.** El fix cierra la ruta `desenlace=LIBERADA`, pero la misma ruta `/cierre` con `desenlace=EJECUTADA` sigue permitiendo que el titular saque una retención `COMPRA_A_ALIADO` confirmada. El efecto es el mismo que F1: la plata vuelve a su disponible y el aliado no cobra (F1-bis).

| ID | veredicto | tu comando | tu salida recortada | motivo |
|---|---|---|---|---|
| R2-1a | PASS | `./gradlew :servicios:nucleo-financiero:integrationTest --tests '*CU13PagoAlAliadoCarreraTest'` (head) | `tests="4" skipped="0" failures="0" errors="0"`; `BUILD SUCCESSFUL in 17s` | El test nuevo `titularNoLiberaUnaRetencionMarcada` y los otros 3 quedan en verde en el head. |
| R2-1b | PASS | `git checkout 3a0f0b0f0~1 -- …/CU13RetenerSaldo.java …/RetencionRepositorio.java` + mismo test; después `git checkout HEAD -- servicios` | `rechaza que el titular libere por /cierre … FAILED` · `Expecting code to raise a throwable.` · `4 tests completed, 1 failed` | Sin el cambio de producto, el test de F1 cae. Reproduce F1. |
| R2-2 | PASS | Mutante: en `RetencionRepositorio.cerrar` reemplazo `"LIBERADA".equals(nuevoEstado) ? …ejecucion_pendiente.isFalse() : noCondition()` por `DSL.noCondition()` y corro el mismo test | `rechaza que el titular libere … FAILED` · `4 tests completed, 1 failed` | La precondición vive solo en el `WHERE` del `UPDATE`: `CU13RetenerSaldo` no tiene un `if` sobre `ejecucion_pendiente`. `motivoDeNoCierre` solo arma el mensaje después de que el `UPDATE` tocó 0 filas. Mutante muerto. |
| R2-3 | PASS | Mismo corredor (head) | `CARRERA \| vuelta 2 pago=PAGADA retencion=EJECUTADA asientos=1`; otras vueltas `pago=AP-CU13-03 retencion=LIBERADA asientos=0`; `vencimientoRespetaLaMarca` y `titularLiberaSinMarca` en verde | Después de la marca, el pago al aliado asienta 120.00 y deja la retención `EJECUTADA`. Sin marca, el vencimiento de 7 días libera y publica `retencion_liberada`. En la carrera gana uno solo y nunca queda liberada y pagada a la vez. |
| **R2-F1bis** | **FAIL** | Test temporal `CU13RevisoraF1bTest` (no se commitea; copia en el scratchpad de la sesión): marca la retención y llama a `retencionCU.ejecutar(retencion, contextoDe(usuario))`, que es lo que hace `BilleteraController.cerrarRetencion` con `desenlace=EJECUTADA` (`BilleteraController.java:200-202`). Después paga al aliado. | `F1b \| antes 380.00 \| 120.00 \| 500.00` → `F1b \| titular /cierre EJECUTADA sobre marcada -> OK estado=EJECUTADA` → `500.00 \| 0.00 \| 500.00` → `F1b \| pago al aliado despues -> AP-CU13-03 Esa retencion ya esta EJECUTADA … asientos=0` | **Bloqueante, mueve dinero.** El fix condiciona solo `nuevoEstado = LIBERADA`. El titular puede pedir `EJECUTADA` (el contrato `EntradaCierreRetencion.desenlace` admite `[LIBERADA, EJECUTADA]`). Así la retención confirmada se cierra sin movimiento en el libro: el disponible vuelve de 380 a 500, el retenido baja a 0, el aliado no cobra y queda 0 asientos. Es F1 por la otra rama del mismo endpoint. Además, `ejecutar` del titular no genera el «movimiento del libro» que promete la descripción del contrato. Corrección sugerida (no implementada): rechazar `/cierre` para retenciones `COMPRA_A_ALIADO` en cualquier desenlace cuando quien llama no es el servicio, o condicionar en el `WHERE` también `EJECUTADA` (`ejecucion_pendiente IS FALSE` o `motivo <> 'COMPRA_A_ALIADO'` fuera de `CU13PagarAlAliado`). Agregar a `CU13PagoAlAliadoCarreraTest` el caso `ejecutar` del titular sobre una retención marcada. |
| R2-4 | OBS | `grep -n AP-CU13-03 servicios/nucleo-financiero/src/main/resources/openapi/nucleo-financiero.yaml`; `grep -rn "AP-CU13-03\|cerrarRetencion" apps/movil/lib apps/web apps/backoffice` | El contrato de `/cierre` sigue diciendo `# AP-CU13-03 RETENCION_YA_EJECUTADA`. Ningún cliente llama a `/cierre` ni mapea `AP-CU13-03`. | No hay código de error nuevo: se reusa `AP-CU13-03` con otro mensaje, sin `detalle.estado` en este caso. El contrato no documenta el nuevo motivo (retención todavía `VIGENTE` pero confirmada). Hoy ningún cliente se ve afectado. Conviene documentarlo al corregir F1-bis. |
| R2-5 | PASS | `git show 3a0f0b0f0 -- apps/movil/package.json`; `gh api repos/…/actions/jobs/145428364843/logs` (job «Frontend — Flutter y Angular», run 47443527387, commit `3a0f0b0f0`) | `test:front` incluye `test/alianzas`; `grep -c test/alianzas/compra_test.dart` → `8`; ningún `❌` en alianzas; `🎉 1274 tests passed.` | O2 resuelto. `2df78424b` no toca `apps/` y su job Frontend estaba `in_progress` al cierre de esta revisión. |
| R2-6 | PASS | `./gradlew :servicios:nucleo-financiero:{test,webTest,integrationTest} :servicios:publicidad:{test,webTest,integrationTest} --continue` | `BUILD SUCCESSFUL in 3m 48s`; nucleo test 112 · webTest 134 · integrationTest 572 · publicidad test 16 · webTest 36 · integrationTest 81; 0 fallos, 0 errores, 0 skip | Regresión de los dos servicios en verde, con el test temporal ya retirado (no aparece en los resultados). |
| R2-7 | PASS | `git diff 4650fde3c..HEAD` filtrado por `^-.*(@Test\|assert)`, `@Disabled\|skip\|only`, secretos y `log.` | Sin aserciones ni tests quitados ni skips. El único `println` nuevo es del test, con UUID sintéticos. | Sin debilitamiento, sin secretos y sin PII en logs. |
| R2-8 | PASS (parcial) | `gh api repos/…/commits/2df78424b…/check-runs` | 9 `success`; `in_progress`: «Formato, reglas propias y compilacion» y «Frontend — Flutter y Angular». 0 en rojo. | No hay ningún rojo propio. Dos jobs seguían corriendo al cierre. |

**No cubierto en la ronda 2:** O1 y O3 siguen como en la ronda 1, sin re-ejecutar. No probé `/cierre` por HTTP de punta a punta: el controlador se leyó y el caso de uso se ejercitó contra PostgreSQL real. Tampoco esperé el cierre de los dos jobs de CI que seguían `in_progress`.
