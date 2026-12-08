# Plan — Retomar el alta con solo el correo, y que no se trabe al volver de segundo plano

- Fecha: 2026-12-03 · Repos afectados: este monorepo (`apps/movil`) · Rama: `claude/mvp-alta-retomar` (desde `origin/dev` 38bede60d) · Predecesor: «Continuar mi registro» (2026-10-30)
- Resultado observable: quien dejó el alta a medias toca «Continuar mi registro» en el login, escribe **solo su correo**, la app le manda el código sola, y al confirmarlo vuelve al paso donde quedó con lo cargado. Salir de la app durante el alta y volver no deja la app trabada.
- Kill-test: en `/registro?continuar=1`, escribir un correo válido y tocar el botón: si no sale un `POST /usuarios/verificaciones/correo`, esto NO está hecho. Con la app anónima, pasar 61 s en segundo plano y volver: si queda la capa de bloqueo, NO está hecho.

## Pedido (textual de Pablo)
«No me deja continuar un proceso de onboarding que por un momento lo deje pendiente, necesito que con solo poner el correo te deje continuar el proceso. Por otro lado, en ocasiones se buguea y no te deja continuar un proceso de onboarding al salir de la app.»
Decisión ya tomada: retomar = correo + código (regla 90), con envío automático del código.

## Hallazgos (fase 1)

Hechos (con ruta):
- F1. En modo continuar, el paso 1 es el mismo `PasoCuenta` del alta nueva: exige **teléfono válido, correo y contraseña de 8+** antes de pedir el código (`pasos_alta/paso_cuenta.dart` `_continuar`, líneas ~147-170). Es lo que «no deja continuar con solo el correo».
- F2. Continuar siempre pide código **nuevo** (`solicitarCodigoCorreo(nuevo: widget.continuar)`), que invalida el anterior y suma emisiones; con el tope por hora (`VerificacionCorreoRepositorio.java:113-130`, AP-CU01-08) un par de intentos dejan a la persona sin poder pedir otro.
- F3. Si el correo ya tiene cuenta (`ACTIVO`, `PENDIENTE_VERIFICACION`, bajas, bloqueos), el servidor responde 422 AP-CU01-03 con `detalle.campo=correo` (`SolicitarVerificacionCorreo.java:38-47`); la app lo muestra como error genérico del paso 1 y no ofrece ir al login. `VerificacionCorreoException` no conserva el código (`dominio/verificacion_correo.dart`).
- F4. El servidor ya permite retomar `INCOMPLETO_KYC` y `PRE_REGISTRO` (`RegistroRepositorio.correoConCuentaActiva`, `BorradorOnboardingRepositorio.resolverResultado`, `CU01RegistrarUsuario` con `usuarioIncompletoPorCorreo`). `PENDIENTE_VERIFICACION` es un alta **terminada** (CU-01 la crea así con documento, `CU01RegistrarUsuario.java:175`) y puede autenticarse (`PuedeAutenticarse.HABILITADOS`): debe ir al login, no a retomar. → **No hace falta cambio de backend.**
- F5. El borrador no guarda la contraseña (correcto); tras restaurar, `contrasena` queda vacía y el alta llega al contrato sin clave.
- F6. `Vigilante` (`dominio/vigilante_de_sesion.dart`) bloquea al volver tras >60 s en segundo plano y tras 5 min sin tocar, **sin mirar si hay sesión** (`app.dart:54-58`). Durante el alta la sesión es anónima. La capa de bloqueo (`app_real.dart:45`) tapa el alta; «Ingresar de nuevo» llama a `Sesion.cerrar`, que con sesión anónima no hace nada (`proveedores/sesion.dart` `cerrar`), así que el candado no se levanta. Sin biometría (o cancelándola) la persona queda trabada; matar la app pierde el alta → cae en F1.
- F7. Ni `ControladorPruebaDeVida` ni la pantalla de cámara del carnet manejan el ciclo de vida: no liberan ni reabren la cámara al ir/volver de segundo plano (el plugin `camera` deja eso a la app).
- F9. `PantallaDeCamara._tomarFoto` no atrapaba el fallo de `tomarFoto()`: con el sensor soltado por el sistema, `_tomando` quedaba en `true` y el botón «Tomar foto» cargando para siempre.
- F10. Con sesión activa, `/registro` recrea el `AltaNotifier` al hidratar y `PantallaDeRegistro.dispose` llama `abandonar()` sobre un `Ref` ya liberado (`UnmountedRefException`, visto en `evidencia/01-repro-b-rojo.txt` versión anterior). Fuera de alcance (no es el alta anónima); anotado como riesgo.
- F11. `PantallaDeRegistro.dispose` llamaba `abandonar()` en plena reconstrucción del árbol al salir con `context.go` («Tried to modify a provider while the widget tree was building»; en release el assert no corre). Aparece con la salida «Iniciar sesión» del retomar.
- F8. El código de correo **no es fijo** en ningún perfil: se genera con `SecureRandom` (`VerificacionCorreoRepositorio.java:91`). El `000000` del segundo factor tampoco existe desde F1.S3.M2/PR #412 (`DesafioPorTipo.java:9-16`, `despliegue/TEST.md:87`).

Desconocidos:
- D1. Si en el teléfono de Pablo el «trabado» fue la capa de bloqueo (F6) o la cámara (F7). Ambas se corrigen; la prueba en el teléfono lo distingue.

Hipótesis descartadas: `generacionDeSesionProvider` reinicia el alta → no, con sesión anónima `generacion` no cambia (`sesion.dart:101,127`). Petición colgada para siempre → no, Dio tiene `connectTimeout` 8 s y `receiveTimeout` 12 s (`dominio/cliente.dart:73-74`) y las banderas de envío se limpian en cada `copiarCon`.

## Alcance
- IN: `apps/movil/lib` (alta, vigilante/app, cámaras del alta) y sus tests; este plan y su reporte.
- Desvío registrado: dos goldens (`h10_alta_contrato_visual_test`, `h8_alta_oscura_test`) llegaban al contrato con `siguiente()` sin elegir clave, un estado que el alta real no produce. Se les fija la clave en el armado (mismas imágenes, misma aserción).
- OUT: backend de identidad (F4: ya cubre los estados); código fijo de correo en TEST (F8: no se cambia, va como ambigüedad); goldens de pantallas no tocadas; generados de `clientes/dart` (el build local los regenera con diferencias previas que no son de este trabajo).
- Ambigüedades registradas:
  - A1. Pablo da por hecho que en TEST el segundo factor es `000000` y pregunta si el código de correo es fijo. No lo es (F8). Supuesto: no se cambia. Confirmar con Pablo si quiere un código fijo de correo **solo** en TEST (decisión de seguridad, regla 90).
  - A2. Dónde pedir la contraseña al retomar. Supuesto: en el último paso (contrato), justo antes de crear la cuenta, para que confirmar el código lleve directo al paso pendiente como pidió Pablo. Confirmar con Pablo.

## H1 — Reproducción con evidencia (fase 5)
**CA:** Dado el código actual, cuando se ejercitan los dos fallos, entonces hay un test en rojo por cada uno que muestra el síntoma.
**DoD:** salida roja pegada en `evidencia/`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H1.S1.M1 | Test que reproduce (b): app anónima vuelve tras 61 s / 5 min | El test falla con la capa bloqueada | `flutter test test/widget/alta_no_se_bloquea_test.dart` → rojo | HECHO (`evidencia/01-repro-b-rojo.txt`: `Expected: false  Actual: <true>` ×2) |
| H1.S1.M2 | Test que reproduce (a): continuar con solo el correo | El test falla: no sale el pedido de código | `flutter test test/identidad/retomar_solo_correo_test.dart` → rojo | HECHO (`evidencia/02-repro-a-rojo.txt`: `Expected: <1> Actual: <0>`) |

## H2 — Volver de segundo plano no traba el alta
**CA:** Dado un alta a medias sin sesión, cuando la persona sale de la app y vuelve (cualquier tiempo), entonces sigue en el mismo paso, con lo cargado, y puede continuar.
**DoD:** tests H2 verdes + suite de bloqueo verde (las sesiones activas se siguen bloqueando).
**Estado:** HECHO (microtareas; regresión en H4)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H2.S1.M1 | Sin sesión activa el vigilante no bloquea, y un candado viejo se olvida | Test H1.S1.M1 verde; con sesión activa sigue bloqueando | `flutter test test/widget/alta_no_se_bloquea_test.dart test/widget/capa_de_bloqueo_test.dart test/unidad/vigilante_test.dart` → verde | HECHO (`evidencia/03-H2S1M1-vigilante-verde.txt` `+43: All tests passed!`; `03b-…` expandido `+26`) |
| H2.S1.M2 | Prueba de vida suelta la cámara al salir y la reabre al volver | Test con cámara falsa: `liberar` al pausar, `iniciar` + escucha al reanudar, la pose vuelve a correr | `flutter test test/identidad/prueba_de_vida_ciclo_de_vida_test.dart` → verde | HECHO (`evidencia/04-H2S1M2-prueba-de-vida.txt` `+15: All tests passed!`) |
| H2.S1.M3 | Cámara del carnet: igual, y una foto que falla no deja el botón cargando para siempre (hallazgo F9: `_tomarFoto` sin `try`) | Test con cámara falsa | `flutter test test/widget/pantalla_camara_ciclo_de_vida_test.dart test/widget/pantalla_camara_de_respaldo_test.dart` → verde | HECHO (`evidencia/05-H2S1M3-camara-carnet.txt` `+8: All tests passed!`) |

## H3 — Retomar con solo el correo
**CA:** Dado un alta a medias, cuando la persona escribe solo su correo en «Continuar mi registro», entonces la app manda el código sin más pasos, y al confirmarlo la lleva al paso pendiente con lo cargado; la contraseña se elige al final. Si el correo ya tiene cuenta, se le ofrece iniciar sesión.
**DoD:** tests de H3 verdes (correcto, límite, inválido) + matriz negativa.
**Estado:** HECHO (microtareas; pirámide en H4)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H3.S1.M1 | `VerificacionCorreoException` conserva código y campo | Un 422 AP-CU01-03 campo correo se reconoce como «cuenta existente» | `flutter test test/identidad/retomar_alta_test.dart` → verde | HECHO (`evidencia/06-H3S1M1-excepcion.txt` `+34: All tests passed!`, incluye re-correr vigilante tras ajuste de lint) |
| H3.S1.M2 | Paso «retomar» con solo el correo y envío automático; reusa la verificación pendiente | Test H1.S1.M2 verde; un solo pedido de código; doble toque no duplica | `flutter test test/identidad/retomar_solo_correo_test.dart` → verde | HECHO (`evidencia/07-H3S1M2-retomar.txt` `+9: All tests passed!`; regresión `evidencia/08-regresion-identidad.txt` `+176`) |
| H3.S1.M3 | Correo con cuenta → aviso y botón «Iniciar sesión» | Widget test: aparece el aviso y el botón lleva a `/ingreso`. Incluye F11: salir de `/registro` con `context.go` modificaba el provider durante la reconstrucción (`abandonar()` en `dispose`); ahora se difiere un microtick y se guarda con `ref.mounted` | mismo test → verde | HECHO (mismo `evidencia/07-…`) |
| H3.S1.M4 | Contraseña al final cuando se retomó | Widget test: en el contrato aparece el campo de clave si falta; con clave cargada no; la verificación desde adentro no la pide | `flutter test test/identidad/retomar_alta_test.dart` → verde | HECHO (`evidencia/10-H3S1M4-clave-al-final.txt` `+7`; goldens del alta sin cambio de imagen `evidencia/09-goldens-tras-M4.txt` `+7`) |
| H3.S1.M5 | Matriz: código incorrecto, sin borrador, borrador inexistente, volver de background a mitad del envío | Cada caso deja el estado recuperable y sin datos ajenos | `flutter test test/identidad test/widget` → verde | HECHO (casos en `retomar_solo_correo_test.dart`; regresión `evidencia/11-regresion-identidad-widget.txt` `+479: All tests passed!`) |

## H4 — Pirámide de cierre y entrega
**CA:** lint, typecheck y suites del móvil en verde; reporte y PR a `dev`.
**DoD:** salidas pegadas.
**Estado:** HECHO (PR #586; peldaño TESTED, falta prueba en dispositivo)

| ID | Microtarea | CA (binario) | DoD | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Lint + typecheck de `apps/movil` | exit 0 | `dart format --output=none --set-exit-if-changed lib test && python3 ../../scripts/verificar_frontend.py movil` y `dart analyze --fatal-infos` → 0 | HECHO (`evidencia/15-piramide-final.txt`: salida «todo ok» del verificador, `No issues found!`) |
| H4.S1.M2 | `test:front` + `test:goldens` + `test:a11y` de `apps/movil` | exit 0 | `flutter test …` → All tests passed | HECHO (`evidencia/15-piramide-final.txt`: +1144, +274, +6) |
| H4.S1.M3 | REPORTE.md + PR a `dev` | PR abierto | URL del PR | HECHO (PR #586) |

No aplica: `./gradlew :servicios:identidad:test`, `testBarrido`, `verificar_criterios` (no se toca Java, F4). Fase 6 (prueba visual en tres viewports y dos temas) se hace con capturas de widget test del paso nuevo; no hay dispositivo iOS en este contenedor.

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin Docker en el contenedor | No se puede correr el backend real ni Testcontainers | No se toca backend; el contrato del servidor se simula con el adaptador de Dio en tres niveles (regla 65) y se declara |
| Sin dispositivo iOS | El ciclo de vida real de la cámara y la biometría no se observan | Tests con `handleAppLifecycleStateChanged` y cámara falsa; prueba manual de Pablo en TestFlight |
