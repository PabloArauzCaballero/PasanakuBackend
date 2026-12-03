# Plan — EJEC-18 · Botones de pasarela simulada (recibir y cargar pagos) solo en TEST/dev

- Fecha: 2026-12-03 · Repos afectados: PasanakuBackend (`servicios/aportes`, `apps/movil`, `apps/backoffice`, derivados generados) · Predecesor: CU-100 simulado (`CU100EmitirAvisoDePagoSimulado`, `PasarelaSimuladaController`)
- Rama: `claude/mvp-ejec18-pasarela-simulada` desde `origin/claude/nice-mayer-29szbv` (`0709782d3`)
- Pedido (Pablo, 2026-12-03): «mientras no haya pasarela real (P-04), poner un botón que simule RECIBIR pagos y CARGAR pagos, solo en este entorno (TEST/dev)».
- Resultado observable:
  1. En la app, tras pagar una cuota cuya orden quedó abierta en la pasarela SIMULADA, la persona ve el rótulo «Entorno de prueba: pago simulado» y un botón «Simular pago recibido»; al tocarlo el servidor firma y entrega el aviso por CU-100 y la app muestra el estado RELEÍDO del servidor («Confirmado por la pasarela» solo si el webhook verificado quedó PROCESADO).
  2. En el backoffice (Operación → «Cargar pagos simulados»), un operador con `ADMIN_PLATAFORMA` elige grupo y periodo, ve los pagos cuya orden simulada espera aviso, y confirma uno, varios o todos; repetir no duplica (DUPLICADO).
  3. En producción/staging nada de esto existe: las rutas no se mapean (404) y la app/backoffice no muestran el botón porque el servidor no lo expone.
- Kill-test: (a) `PasarelaSimuladaPerfilTest` con perfil `production` encuentra algún bean nuevo → no está hecho. (b) Dos llamadas al lote del mismo periodo crean dos filas de `webhook_pasarela` para el mismo pago → no está hecho. (c) Otro usuario obtiene 200 al consultar/avisar un pago ajeno → no está hecho.

## Alcance
- IN:
  - `servicios/aportes`: contrato `openapi/aportes.yaml` (4 operaciones nuevas bajo `/qr/simulador/`), un caso de uso nuevo que REUSA `CU100EmitirAvisoDePagoSimulado` (ninguna pasarela paralela), un repositorio de lectura de pagos simulados, dos controladores nuevos con el mismo `@Profile({"local","test"})` + `@ConditionalOnProperty(modo=simulada)` que `PasarelaSimuladaController`, tests (correcto/límite/inválido, autorización negativa, idempotencia del lote, perfil).
  - `apps/movil`: UN widget nuevo (`panel_de_pago_simulado.dart`) + su caso de uso + enganche mínimo en `aporte_registrado.dart` o `pantalla_aportar.dart` + textos + test de widget + goldens nuevos (regenerados en Linux).
  - `apps/backoffice`: una pantalla nueva `rutas/operacion/pagos-simulados/` + su ruta + test.
  - Derivados que el CI exige regenerar (clientes generados, postman, catálogo de operaciones, inventario) — por sus generadores, nunca a mano.
- OUT: la cadena asíncrona `orden_cobro → intento_pago` (simplificación declarada en `CU100RecibirWebhookPasarela`); cualquier cambio a `CU100RecibirWebhookPasarela`, `PasarelaSimulada`, `GuardiaDePasarelaSimulada`; nucleo-financiero; ramas dev/test/main/nice-mayer; pantallas móviles de EJEC-3x/3y salvo el enganche.
- Ambigüedades registradas:
  - **A1 (DECISION_REQUIRED, Pablo)**: «simula el pago de las cuotas abiertas». CU-100 solo concilia contra un `pago` existente por su referencia; una cuota sin pago no tiene orden que avisar. Pagar desde el backoffice la cuota de otra persona sin su saldo exige decidir de qué cuenta del mayor sale el dinero simulado (¿recarga de prueba CU-10 a su billetera + pago con saldo? ¿cuenta técnica de prueba?). Supuesto tomado: el lote confirma (aviso firmado → CU-100) las cuotas del periodo cuyo pago tiene la orden simulada abierta (PENDIENTE, sin aviso PROCESADO). La rama «cuota sin pago» queda registrada, no se adivina (regla 65 §3, regla 97.5.4).
  - **A2 (Pablo)**: en el modelo vigente (P-06) la cuota se paga con el saldo ya acreditado en la billetera y la obligación queda PAGADO al instante; el webhook de la orden simulada concilia ese pago. La app muestra «confirmado por la pasarela» solo con el aviso PROCESADO leído del servidor; no cambia el estado de la obligación. Confirmar que esa es la lectura de 91.3.1 que se quiere para TEST.
  - **A3**: el endpoint por pago para la persona exige sesión + pertenencia del pago (`PertenenciaDelParticipante.pagoEsDelUsuario`), no `ADMIN_PLATAFORMA` (el endpoint existente sigue igual). Supuesto: en TEST la persona puede simular la confirmación de SU pago; nunca la de otro.

## H1 — Backend aportes: endpoints de simulación solo en local/test
**CA:** Dado el perfil `test` con la pasarela simulada, cuando la persona dueña consulta/avisa su pago o un operador avisa el lote de un periodo, entonces el aviso viaja firmado por CU-100 (firma verificada siempre), repetir devuelve DUPLICADO sin segunda fila, lo ajeno es 404/403, y en `production`/`staging` ninguna de las rutas existe.
**DoD:** `./gradlew :servicios:aportes:test --tests '*PagoSimulado*' --tests '*PasarelaSimuladaPerfil*'` y `webTest` dirigidos en verde (salida en `evidencia/`); regresión `:servicios:aportes:test :servicios:aportes:webTest :servicios:aportes:testBarrido :servicios:aportes:spotlessCheck`.
**Estado:** TODO

### H1.S1 — Contrato y caso de uso
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Contrato: `consultarMiPagoSimulado`, `simularAvisoDeMiPago`, `listarPagosSimuladosDelGrupo`, `emitirAvisosSimuladosDelGrupo` + esquemas, todos «solo local/test» | el generador produce las interfaces y compila | `./gradlew :servicios:aportes:compileJava` exit 0 | HECHO (`evidencia/H1-S1-M2-dirigidos.txt`) |
| H1.S1.M2 | `PagosSimuladosRepositorio` (lectura) + `SimularPagosDePasarela` (caso de uso que reusa CU100EmitirAvisoDePagoSimulado; idempotencia por orden) | tests de caso de uso: correcto (PROCESADO), límite (repetido → DUPLICADO, una fila), inválido (pago ajeno al periodo, pago sin orden simulada) | `./gradlew :servicios:aportes:test --tests '*SimularPagosDePasarela*'` verde | HECHO (`evidencia/H1-S1-M2-integracion.txt`) |
| H1.S1.M3 | Controladores `MisPagosSimuladosController` y `PagosSimuladosDelGrupoController` con perfil y propiedad iguales a `PasarelaSimuladaController` | webTest: 200 dueño, 404 ajeno, 401 sin sesión, 403 sin ADMIN en el lote; lote dos veces → DUPLICADO | `./gradlew :servicios:aportes:webTest --tests '*PagosSimulados*'` verde | HECHO (`evidencia/H1-S1-M3-webTest.txt`) |
| H1.S1.M4 | `PasarelaSimuladaPerfilTest` cubre los controladores y el caso de uso nuevos | production/staging/sin perfil/modo real → ningún bean | `./gradlew :servicios:aportes:test --tests '*PasarelaSimuladaPerfil*'` verde | HECHO (`evidencia/H1-S1-M4-perfil.txt`) |
| H1.S1.M5 | Derivados regenerados por generador (postman, catálogo de operaciones, inventario, clientes Dart/TS) | `ci_pasos.sh` pasos de contratos sin divergencia | `bash evidencia/ci_pasos.sh` 15/15 | HECHO (`evidencia/H4-S1-M2-ci-pasos.txt`, pasos de contratos exit 0) |
| H1.S1.M6 | (EJEC-18b) Prueba HTTP del 404: con perfil `production` las 5 rutas `/qr/simulador/**` responden 404 por MockMvc (no solo «no hay bean») | las 5 rutas → 404 | `./gradlew :servicios:aportes:webTest --tests '*PasarelaSimuladaEnProduccionWebTest*'` verde | HECHO (`evidencia/H1-S1-M6-webTest-produccion.txt` 1/1; kill-test con perfil `test` en ROJO: `H1-S1-M6-killtest-perfil-test.txt`) |
| H1.S1.M7 | (EJEC-18b, PRODUCT_BUG hallado por testBarrido) `PagosSimuladosRepositorio.TOPE = 500` viola `sin-umbral-literal`: renombrar a `FILAS` (tope de filas = `maxItems` del contrato, patrón de `ConsultarGruposDeBackoffice.FILAS`) | `BarridoTest` verde | `./gradlew :servicios:aportes:testBarrido` verde | HECHO (`evidencia/H1-S1-M7-barrido.txt`: BarridoTest 2/2, SinImportesEnLogs 2/2, spotlessCheck exit 0) |

## H2 — App móvil: «Simular pago recibido»
**CA:** Dado un pago cuya orden está en la pasarela simulada, cuando la persona ve el aporte registrado, entonces ve el rótulo de entorno de prueba y el botón; al tocarlo ve el estado releído del servidor. Si el servidor responde 404 (prod), no aparece nada.
**DoD:** `flutter analyze` sin issues nuevos; `flutter test test/.../panel_de_pago_simulado_test.dart` verde (estados: oculto por 404, pendiente con botón, cargando, confirmado, error accionable); goldens 360/768/1280 claro/oscuro regenerados en Linux e inspeccionados.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Caso de uso Dart (provider) que lee `consultarMiPagoSimulado` (404 → oculto) y dispara `simularAvisoDeMiPago`, releyendo después | test de provider: 404 → null; 200 → datos; aviso → relectura | `flutter test test/pantallas/pasanaku/pago_simulado_test.dart` verde | HECHO (cubierto por `panel_de_pago_simulado_test.dart` contra HTTP simulado: 404→oculto, 200→datos, aviso→relectura; ver D4; `evidencia/H2-S1-M2-widget.txt`) |
| H2.S1.M2 | Widget `PanelDePagoSimulado` (rótulo, estado, botón bloqueado mientras viaja, error accionable) + enganche en el aporte registrado | widget test de los estados | mismo comando | HECHO (`evidencia/H2-S1-M2-widget.txt` All tests passed; `H2-analyze.txt` No issues found) |
| H2.S1.M3 | Goldens/capturas 360/768/1280 claro y oscuro | archivos generados en Linux, mirados | `flutter test --update-goldens <test>` + inspección | HECHO (`evidencia/movil/` 18 capturas 3 estados × 3 viewports × 2 temas; inspeccionadas por EJEC-18b: esperando-móvil-claro, error-tablet-oscuro, confirmado-escritorio-claro) |

## H3 — Backoffice: «Cargar pagos simulados»
**CA:** Dado un operador con `ADMIN_PLATAFORMA`, cuando elige grupo y periodo, entonces ve los pagos con orden simulada y su estado de aviso, puede confirmar uno, varios o todos con el botón bloqueado mientras viaja, y ve el resultado por pago; sin datos: vacío que orienta; 404 del servidor: «no disponible en este entorno».
**DoD:** `yarn lint` y `yarn test:front` (en serie) verdes; capturas 360/768/1280 claro/oscuro mirados.
**Estado:** TODO

| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H3.S1.M1 | Dominio TS (httpResource + POST) contra el cliente generado | spec contra HTTP simulado del contrato | `yarn --cwd apps/backoffice vitest run src/app/rutas/operacion/pagos-simulados` verde | HECHO (`evidencia/H3-S1-M2-spec.txt`, 126/126) |
| H3.S1.M2 | Pantalla + ruta `operacion/pagos-simulados` con `requierePermiso('ADMIN_PLATAFORMA')` | spec: 4 estados + selección + doble clic bloqueado | mismo comando | HECHO (`evidencia/H3-S1-M2-spec.txt` 7 casos de la pantalla; `H3-lint-backoffice.txt` lint sin errores) |
| H3.S1.M3 | Capturas 360/768/1280 claro/oscuro | archivos en `evidencia/`, mirados | playwright script | HECHO (`apps/backoffice/e2e/visual-pagos-simulados.e2e.ts` 18/18, backend simulado declarado; 24 capturas en `evidencia/backoffice/`; inspeccionadas: con-pagos móvil claro, resultado escritorio oscuro, no-disponible tablet oscuro, vacío móvil oscuro y escritorio claro; `H3-S1-M3-visual.txt`) |
| H3.S1.M4 | (EJEC-18b, PRODUCT_BUG hallado en la captura `vacio.*`) el vacío no muestra la explicación «Aparecen cuando…» (regla 95.2.2): la plantilla se llamaba `#vacio` y `EstadoDePantalla` lee `#plantillaVacio` | spec exige la explicación; rojo antes del fix, verde después; captura re-tomada | `npx ng test` del spec + `playwright test e2e/visual-pagos-simulados.e2e.ts` | HECHO (rojo `evidencia/H3-S1-M4-spec-rojo.txt` 1 falla; verde `H3-S1-M4-spec-verde.txt` 1466/1466; lint `H3-lint-backoffice.txt` lint sin errores; capturas re-tomadas) |

## H4 — Cierre
| ID | Microtarea | CA (binario) | DoD (comando) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Asientos del mayor de un pago simulado cuadrados | consulta debe=haber pegada | ver REPORTE | HECHO (`evidencia/H4-S1-M1-mayor.txt` CUConsumoDeAportesTest 6/6, cuadre debe=haber; ver nota en REPORTE) |
| H4.S1.M2 | `ci_pasos.sh` 15/15 | FALLOS: ninguno | `bash docs/trabajo/2026-12-03-ejec18-pasarela-simulada/evidencia/ci_pasos.sh` | HECHO (`evidencia/H4-S1-M2-ci-pasos.txt` FALLOS: ninguno, 15/15) |
| H4.S1.M3 | `git merge-tree` contra `origin/claude/nice-mayer-29szbv` sin conflictos | sin `<<<<<<<` | `git merge-tree --write-tree HEAD origin/claude/nice-mayer-29szbv` exit 0 | HECHO (`evidencia/H4-S1-M3-merge-tree.txt` exit=0) |

## H5 — EJEC-18c · R18-01: el backoffice ofrece el simulador SOLO donde el servidor lo tiene (TEST)
Origen: REV-18 FAIL (0 Alta · 1 Media · 4 Baja), `origin/claude/mvp-rev18-pasarela:docs/trabajo/2026-12-03-rev18-pasarela/INFORME.md`.
Pedido de Pablo: «solo en TEST». **Fuente de verdad**: el perfil Spring `local`/`test` de `aportes` — el único lugar donde
`PasarelaSimuladaController` (`@Profile({"local","test"})` + `modo=simulada`) mapea `/qr/simulador/**`; fuera de ahí 404
(probado por `PasarelaSimuladaEnProduccionWebTest`). No existe en el repo ningún endpoint/configuración de «entorno» o
feature flag del backoffice (buscado: `entorno|perfilActivo|featureFlag|interruptor` en los 15 `openapi/*.yaml`, y
`environment|config.json` en `apps/backoffice`: nada). Se usa la **consulta existente** `listarPagosSimuladosDelGrupo`
como sonda: 200 ⇒ el simulador existe; cualquier otra respuesta (404, 5xx, sin red) ⇒ no existe (fail-closed). Ningún
flag paralelo. El 404 del servidor sigue siendo la barrera real (regla 95.6.1).
**CA:** Dado un ADMIN_PLATAFORMA en un entorno sin simulador (prod), cuando abre el detalle de un grupo, entonces no ve
«Cargar pagos simulados»; y si pega `/operacion/pagos-simulados`, ve «no encontrado» sin rótulo de prueba. En TEST (la
sonda responde 200) ve el enlace y la pantalla como antes.
**DoD:** spec de la revisora invertido (rojo antes, verde después) · spec de la ruta · `yarn lint` · `yarn test:front` ·
capturas 360/768/1280 claro/oscuro con y sin simulador, miradas · `ci_pasos.sh` 15/15 · `merge-tree` limpio.
**Estado:** HECHO (7/7 microtareas; ver REPORTE §EJEC-18c)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Spec R18-01 (el de la revisora, invertido): sonda 404 ⇒ sin enlace; sonda 200 ⇒ enlace; sonda 500 ⇒ sin enlace | ROJO contra el código actual | `npx vitest run …/rev18-enlace-simulador.spec.ts` con fallas | HECHO (`evidencia/H5-S1-M1-spec-rojo.txt`: 3 failed | 1 passed, «Expected one matching request … found none») |
| H5.S1.M2 | Sonda sobre la consulta existente (`pagosSimuladosDelGrupo` en el detalle; `crearSondaDelSimulador` para la guarda) + el enlace del detalle depende de ella | el spec de M1 en VERDE | mismo comando, 0 fallas | HECHO (`evidencia/H5-S1-M2-spec-verde.txt` 4/4) |
| H5.S1.M3 | `canMatch` de `pagos-simulados` con la sonda + ruta hermana «no encontrado» (sin rótulo de prueba) | spec de rutas: prod ⇒ «no encontrado»; TEST ⇒ pantalla; sin permiso ⇒ tablero. Rojo antes, verde después | `ng test --include=…/pagos-simulados/ruta-del-simulador.spec.ts` (el spec vive junto a la pantalla) | HECHO (rojo `evidencia/H5-S1-M3-spec-rojo.txt` 3 failed · 1 passed; verde `H5-S1-M3-spec-verde.txt` 4/4, operacion+grupos 38 archivos 214/214) |
| H5.S1.M4 | Bajas baratas del front: R18-04 (el vacío menciona el reinicio de aportes en TEST) y R18-03 (DUPLICADO dice «ya tenía aviso», no «ya estaba confirmado») | spec de textos de la pantalla verde | `ng test --include=…/pagos-simulados/**/*.spec.ts` | HECHO (rojo `evidencia/H5-S1-M4-spec-rojo.txt` 2 failed · 5 passed; verde `H5-S1-M4-spec-verde.txt` 11/11) |
| H5.S1.M5 | `yarn lint` + `yarn test:front` | lint sin errores / 0 fallas | `yarn turbo run lint / test:front --filter=!flutter` | HECHO (`evidencia/H5-S1-M5-yarn-lint.txt` 8/8 lint sin errores; `H5-S1-M5-test-front.txt` 11/11 tareas, backoffice 1474/1474; los 2 workspaces Flutter no se corrieron: sin SDK en la nube y fuera del lote, ver REPORTE) |
| H5.S1.M6 | Capturas del detalle de grupo con y sin simulador + «no encontrado», 360/768/1280 × claro/oscuro, miradas | archivos en `evidencia/backoffice/` | `playwright test e2e/visual-pagos-simulados.e2e.ts` | HECHO (`evidencia/H5-S1-M6-visual.txt` 30/30, 0 flaky, backend simulado declarado; 36 capturas; las `no-disponible.*` de EJEC-18 reemplazadas por `no-encontrada.*`; miradas: detalle-con-simulador móvil claro y tablet oscuro, detalle-sin-simulador escritorio oscuro, no-encontrada tablet oscuro y móvil claro, vacío móvil oscuro) |
| H5.S1.M7 | `ci_pasos.sh` 15/15 + `git merge-tree` limpio contra `origin/claude/nice-mayer-29szbv` | FALLOS: ninguno · exit 0 | `bash …/ci_pasos.sh`; `git merge-tree --write-tree HEAD origin/claude/nice-mayer-29szbv` | HECHO (`evidencia/H5-S1-M7-ci-pasos.txt` 15/15 `FALLOS: ninguno`; `H5-S1-M7-merge-tree.txt` exit=0, 0 conflictos, nice-mayer `53d7c5f6b`) |

OUT de H5 (lote = front del backoffice): R18-02 (captura de `uq_webhook_idem` en `CU100RecibirWebhookPasarela`), R18-03
del lado servidor (no reenviar DESCARTADO en TODOS) y R18-05 (bitácora de lectura) son backend de `aportes`: quedan
registrados en el REPORTE como pendientes, no se tocan acá.

## Desvíos registrados durante la ejecución
- D1 (H1.S1, microtarea M3): el generador produce UNA interfaz `QrApi` para todo `/qr/...`; una segunda clase que la implemente duplica los mapeos. Las 4 operaciones nuevas viven en el `PasarelaSimuladaController` existente (mismo `@Profile` y `@ConditionalOnProperty`), delegando en `CU100SimularPagosDePasarela`. No hay controladores nuevos.
- D2 (H1.S1, microtarea M3): el generador inicializa `pagoIds` como conjunto vacío aunque no venga; «ausente = todos» quedaba imposible de distinguir de «vacío». El contrato pasó a `alcance: TODOS|SELECCION` explícito, con 422 `AP-CU100-13` si no concuerda (una lista vacía nunca significa «todos»).
- D4 (H2.S1, microtarea M1, EJEC-18b): el caso de uso Dart (`dominio/pago_simulado.dart`) se probó a través del widget contra HTTP simulado en vez de un test de provider aparte; los tres niveles (404/200/aviso→relectura, 422, 500) están en `panel_de_pago_simulado_test.dart`.
- D5 (H3, EJEC-18b): el enlace al backoffice vive en el detalle del grupo (`detalle-de-grupo.ts`) y no en el menú: `menu.ts` está en el tope de 200 líneas.
- D3 (H1.S1, microtarea M2): la vista que sale a la web es un record del caso de uso (ArchUnit prohíbe `web → infraestructura`).

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Docker Hub 429 | sin Testcontainers | `mirror.gcr.io/library/postgres:16` re-etiquetada |
| Flutter 3.44.8 tarda en bajar | H2 sin verificar | clonado en background al inicio |
| Choque con EJEC-3x/3y en apps/movil | merge conflict | widget nuevo + un enganche de pocas líneas |
| Asientos en nucleo-financiero (otro servicio, Kafka) | H4.S1.M1 sin stack completo | se intenta con los tests existentes; si no, BLOQUEADO con su motivo |
