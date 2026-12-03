# Reporte — Retomar el alta con solo el correo, y que no se trabe al volver de segundo plano

> **AVANCE: 12 / 13 — 92,3 %.**

- Fecha: 2026-12-03 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/mvp-alta-retomar` (desde `origin/dev` `38bede60d`) · PR: pendiente al escribir esta versión → `dev` (sin mergear)
- Peldaño de evidencia alcanzado: **`TESTED`** para `apps/movil` (tests dirigidos y regresión del módulo en verde, prueba visual de las pantallas nuevas en 3 tamaños × 2 temas, mirada). **No** es `VERIFIED`: el servidor se simuló con el adaptador de Dio (doble declarado, regla 65) y no hubo teléfono; falta que Pablo lo pruebe en TestFlight contra TEST.
- Backend: **no se tocó** (el servidor ya permite retomar los estados que corresponde, ver F4). No aplica `./gradlew :servicios:identidad:test`, `testBarrido` ni `verificar_criterios`.

## Causa raíz de cada fallo

### (a) «No me deja continuar con solo el correo»
Reproducido: `evidencia/02-repro-a-rojo.txt` (`Expected: <1> Actual: <0>`: escribir solo el correo y tocar «Continuar» no pedía ningún código).

1. **El paso de «Continuar mi registro» era el paso 1 del alta nueva** (`PasoCuenta`): exigía celular válido, correo y una contraseña de 8+ **antes** de pedir el código. Sin esos tres datos no salía el pedido.
2. **Siempre pedía un código nuevo** (`solicitarCodigoCorreo(nuevo: true)`), que invalida el anterior y suma emisiones: con el tope por hora del servidor (AP-CU01-08) unos pocos intentos dejaban a la persona sin poder pedir otro.
3. **Si el correo ya tenía cuenta terminada** (`ACTIVO`, `PENDIENTE_VERIFICACION`, etc.) el servidor respondía AP-CU01-03 y la app lo mostraba como error genérico, sin ofrecer el login.

El servidor **no** era el problema: `SolicitarVerificacionCorreo` solo corta las cuentas que no son alta a medias (`RegistroRepositorio.correoConCuentaActiva` excluye `INCOMPLETO_KYC` y `PRE_REGISTRO`), y `BorradorOnboardingRepositorio.resolverResultado` devuelve el borrador o los datos del usuario incompleto al confirmar el código. `PENDIENTE_VERIFICACION` es un alta **terminada** (CU-01 la crea así con documento) que puede iniciar sesión: corresponde login, no retomar.

### (b) «Se buguea y no te deja continuar al salir de la app»
Reproducido: `evidencia/01-repro-b-rojo.txt` (`Expected: false Actual: <true>` ×2).

1. **El candado de la app se ponía sin sesión.** `Vigilante` bloquea al volver tras >60 s en segundo plano y tras 5 min sin tocar (`dominio/vigilante_de_sesion.dart`), y no miraba si había sesión. Durante el alta la sesión es anónima, así que ir al correo a buscar el código (más de un minuto) o leer el contrato con calma dejaba la capa de bloqueo encima del alta. «Ingresar de nuevo» cierra la sesión, y `Sesion.cerrar` con sesión anónima **no hace nada**: el candado no se levantaba nunca. Sin biometría, o cancelándola, la persona quedaba trabada; matar la app perdía el alta en memoria y la mandaba al fallo (a).
2. **La cámara no manejaba el ciclo de vida.** Ni la prueba de vida ni la cámara del carnet soltaban o reabrían el sensor al ir/volver de segundo plano (el plugin deja eso a la app): al volver, el visor podía quedar congelado y la pose sin avanzar.
3. **La foto del carnet podía dejar el botón cargando para siempre:** `PantallaDeCamara._tomarFoto` no atrapaba el fallo de `tomarFoto()` (p. ej. sensor soltado por el sistema), y `_tomando` quedaba en `true`.

Hipótesis descartadas con evidencia de código: el `AltaNotifier` no se reinicia por cambio de sesión durante el alta anónima (`generacion` solo cambia al abrir/cerrar sesión, `proveedores/sesion.dart`); no hay peticiones colgadas para siempre (Dio con `connectTimeout` 8 s y `receiveTimeout` 12 s, `dominio/cliente.dart`).

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Reproducido (b): con sesión anónima, volver tras 3 min o 6 min sin tocar dejaba el candado | `flutter test test/widget/alta_no_se_bloquea_test.dart` | ROJO esperado · `evidencia/01-repro-b-rojo.txt` |
| H1.S1.M2 | Reproducido (a): con solo el correo no salía el pedido de código | `flutter test test/identidad/retomar_solo_correo_test.dart` (versión sobre la UI vieja, commit `907c20de4`) | ROJO esperado · `evidencia/02-repro-a-rojo.txt` |
| H2.S1.M1 | Sin sesión, el vigilante no bloquea; con sesión activa sigue bloqueando | `flutter test --reporter expanded test/unidad/vigilante_test.dart test/widget/alta_no_se_bloquea_test.dart test/widget/capa_de_bloqueo_test.dart` | PASS +26 · `evidencia/03b-H2S1M1-expandido.txt` (y +43 con toda la suite de bloqueo en `03-…`) |
| H2.S1.M2 | La prueba de vida suelta la cámara al irse y la reabre al volver, repitiendo la pose; una foto cortada por salir no cuenta como rechazo; `inactive` solo no suelta | `flutter test --reporter expanded test/identidad/prueba_de_vida_ciclo_de_vida_test.dart test/widget/prueba_de_vida_test.dart` | PASS +15 · `evidencia/04-H2S1M2-prueba-de-vida.txt` |
| H2.S1.M3 | La cámara del carnet hace lo mismo, y una foto fallida muestra el error y deja reintentar | `flutter test --reporter expanded test/widget/pantalla_camara_ciclo_de_vida_test.dart test/widget/pantalla_camara_de_respaldo_test.dart` | PASS +8 · `evidencia/05-H2S1M3-camara-carnet.txt` |
| H3.S1.M1 | El rechazo del código de correo conserva código y campo; AP-CU01-03 sobre `correo` se reconoce como «cuenta existente» (y no otros) | `flutter test test/identidad/retomar_alta_test.dart …` | PASS +34 · `evidencia/06-H3S1M1-excepcion.txt` |
| H3.S1.M2 | «Continuar mi registro» pide **solo el correo**; un toque manda el código (sin `nuevo`, doble toque = un pedido) y pasa a confirmarlo; al confirmar salta al paso pendiente con lo cargado | `flutter test --reporter expanded test/identidad/retomar_solo_correo_test.dart` | PASS +9 · `evidencia/07-H3S1M2-retomar.txt` |
| H3.S1.M3 | Correo con cuenta terminada → aviso «Ese correo ya tiene una cuenta» + «Iniciar sesión» que lleva al login (y arreglo F11: salir de `/registro` con `context.go` ya no modifica el provider en plena reconstrucción) | mismo | PASS · mismo archivo |
| H3.S1.M4 | Quien retomó elige la contraseña antes del contrato (mismas reglas que el paso 1, función compartida `errorDeClaveDelAlta`); la verificación desde adentro no la pide | `flutter test --reporter expanded test/identidad/retomar_alta_test.dart` | PASS +7 · `evidencia/10-H3S1M4-clave-al-final.txt` |
| H3.S1.M5 | Matriz: código incorrecto, verificación inexistente, sin borrador, correo mal escrito, volver de segundo plano a mitad del envío | `flutter test test/identidad test/widget` | PASS +479 · `evidencia/11-regresion-identidad-widget.txt` |
| H4.S1.M1 | Lint y typecheck de `apps/movil` | `dart format --output=none --set-exit-if-changed lib test && python3 ../../scripts/verificar_frontend.py movil` · `dart analyze --fatal-infos` | PASS · `evidencia/15-piramide-final.txt` |
| H4.S1.M2 | `test:front`, `test:goldens`, `test:a11y` de `apps/movil` tras el último cambio de código | ver abajo | PASS +1144 · +274 · +6 · `evidencia/15-piramide-final.txt` |

## A medias
### H4.S1.M3 — Reporte y PR
- Qué anda: este reporte, el plan y toda la evidencia están en la rama y subidos.
- Qué no anda: nada; falta el paso administrativo.
- Qué falta exactamente: abrir el PR a `dev` y anotar su número acá.
- Dónde quedó: rama `claude/mvp-alta-retomar`, compila (`dart analyze` sin issues).

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| Prueba en teléfono (TestFlight contra TEST) | TODO | Pablo, después de que la orquestadora mergee y promueva a `test` (ver «Qué tiene que probar Pablo») |
| A1 — código fijo de correo en TEST | `DECISION_REQUIRED` | Pablo (decisión de seguridad, regla 90) |

## Qué tiene que probar Pablo en el teléfono (TestFlight contra TEST)
1. **Retomar con solo el correo.** Empezá un alta, llegá al menos al paso del carnet (el borrador se guarda desde ahí), cerrá la app del todo. Abrí, en el login tocá «Continuar mi registro», escribí **solo** el correo y tocá «Enviarme el código». Tiene que llegar el correo y pasar sola a la pantalla del código; al confirmarlo, volvés al paso donde quedaste con nombre, celular, etc. Al llegar al contrato te pide la contraseña.
2. **Correo que ya tiene cuenta.** En «Continuar mi registro», poné el correo de una cuenta ya creada: tiene que decir «Ese correo ya tiene una cuenta» con «Iniciar sesión».
3. **Salir y volver sin trabarse.** En medio del alta (por ejemplo, en la pantalla del código), andá a Mail a buscar el código, quedate más de un minuto y volvé: **no** debe aparecer el candado y tenés que poder seguir. Lo mismo dejando el teléfono quieto 5 minutos en el contrato.
4. **Cámara.** En la foto del carnet y en la prueba de vida, mandá la app a segundo plano con la cámara abierta y volvé: el visor tiene que volver a moverse y la pose arrancar de nuevo.
5. **Control:** con una sesión iniciada, salir más de un minuto **sí** debe pedir el desbloqueo (eso no cambió).

## Evidencia
Índice de `evidencia/` (salidas literales completas en cada archivo):

```text
00-baseline-flutter.txt          baseline antes de tocar: +26 All tests passed!
01-repro-b-rojo.txt              ROJO (b): Expected: false  Actual: <true> (×2)
02-repro-a-rojo.txt              ROJO (a): Expected: <1>  Actual: <0>
03-H2S1M1-vigilante-verde.txt    00:06 +43: All tests passed!
03b-H2S1M1-expandido.txt         00:03 +26: All tests passed!
04-H2S1M2-prueba-de-vida.txt     00:06 +15: All tests passed!
05-H2S1M3-camara-carnet.txt      00:03 +8: All tests passed!
06-H3S1M1-excepcion.txt          00:10 +34: All tests passed!
07-H3S1M2-retomar.txt            00:04 +9: All tests passed!
08-regresion-identidad.txt       00:40 +176: All tests passed!   (antes de H3.S1.M4)
09-goldens-tras-M4.txt           00:02 +7: All tests passed!
10-H3S1M4-clave-al-final.txt     00:01 +7: All tests passed!
11-regresion-identidad-widget.txt 01:59 +479: All tests passed!
12/13/14-…                       primera pirámide (lint OK, +1144, +274, +6)
15-piramide-final.txt            re-corrida tras el último cambio de código:
```

```text
$ dart format --output=none --set-exit-if-changed lib test && python3 ../../scripts/verificar_frontend.py movil
Formatted 743 files (0 changed) in 1.71 seconds.
TODO OK
EXIT lint 0
$ dart analyze --fatal-infos
No issues found!
$ flutter test test/unidad test/widget test/contrato test/identidad test/pasanaku test/billetera test/navegacion --timeout 60s
03:06 +1144: All tests passed!
$ flutter test test/goldens --timeout 60s
00:56 +274: All tests passed!
$ flutter test test/a11y --timeout 60s
00:02 +6: All tests passed!
```

**Prueba visual (fase 6, regla 95.7).** `flutter test test/capturas/alta_retomar_capturas_test.dart --update-goldens` → `+24: All tests passed!`: 4 estados (retomar, correo con cuenta, clave al final, sin borrador) × móvil 360×740 / tablet 768×1024 / escritorio 1280×900 × claro/oscuro, texto al 130 %. Las PNG **no se versionan** (el CI `scripts/ci/sin_capturas.sh` lo prohíbe; quedan en `evidencia/capturas/`, ignoradas por su `.gitignore`, y se regeneran con ese comando). Se miraron: tras la primera mirada se ocultó la intro «Primero, tu contacto y una contraseña…» en el paso de retomar (contradecía el pedido) y se acortó el aviso para que el botón quede más arriba en móvil; la segunda tanda se ve bien en ambos temas, sin recortes ni desbordes.

## No cubierto
- **Servidor real.** Todo el retomar se probó contra el adaptador de Dio (doble del contrato `identidad.yaml` en tres niveles). No había Docker en el contenedor: ni `identidad` levantado ni Testcontainers. Pendiente de verificar contra TEST (Pablo).
- **Dispositivo.** Ciclo de vida real de iOS (cámara, biometría, envío con la app suspendida) solo simulado con `handleAppLifecycleStateChanged` y cámaras falsas.
- `yarn lint` / `yarn typecheck` de la raíz (todas las apps): se corrieron los scripts `lint` y `typecheck` de `apps/movil` (los únicos tocados), no la orquestación de turbo sobre todo el monorepo.
- Que el borrador se guarde desde el paso del carnet en adelante (antes no hay borrador porque el código todavía no está confirmado: `BorradorOnboardingRepositorio.validarEstadoToken`). Quien cierra la app en la pantalla del código y retoma confirma el código y vuelve al paso 1 con el correo ya confirmado (caso «sin borrador», probado).
- Lectores de pantalla reales (solo los tests de `test/a11y` y nombres accesibles por etiqueta en los tests nuevos).

## Desvíos del plan
- H2.S1.M3 creció: además del ciclo de vida, se arregló F9 (botón «Tomar foto» cargando para siempre si la foto falla). Registrado en el plan.
- H3.S1.M3 creció: F11 (`PantallaDeRegistro.dispose` modificaba el provider durante la reconstrucción al salir con `context.go`). Se difiere a un microtick y se guarda con `ref.mounted`.
- Para no pasar el tope de 200 líneas (`scripts/verificar_frontend.py`) se movieron piezas a `part` (patrón ya usado en `capa_de_bloqueo_*.dart`): `controlador_prueba_de_vida_ciclo.dart`, `pantalla_camara_ciclo.dart`, `pantalla_registro_cierre.dart` (el cierre del alta, sin cambio de lógica salvo `context.mounted` → `mounted`), y la excepción del código de correo a `verificacion_correo_guardada.dart`. La validación de la clave pasó a `dominio/clave_del_alta.dart` para compartirla entre el paso 1 y la clave al final.
- Dos goldens (`h10_alta_contrato_visual_test`, `h8_alta_oscura_test`) llegaban al contrato con `siguiente()` sin elegir clave, un estado que el alta real no produce; se les fija la clave en el armado. **Las imágenes no cambiaron** (corren contra los PNG existentes) y las aserciones son las mismas.
- El checkout principal tenía un `gradlew.bat` marcado como modificado por normalización de fin de línea que impedía cambiar de rama; se trabajó en un worktree (`/home/user/alta-retomar`). Quedó un `git stash` con ese ruido en el checkout principal (sin contenido real).
- `./gradlew generateOpenApiClients` + `generar-clientes.sh` regeneraron `clientes/dart/{nucleo-financiero,organizador}/lib/*.dart` con diferencias previas a este trabajo: **no se commitearon**.

## Riesgos residuales
- F10 (fuera de alcance, no es el alta anónima): con sesión **activa**, abrir `/registro` recrea el `AltaNotifier` al hidratar la sesión; antes daba `UnmountedRefException` al salir. La guarda `ref.mounted` agregada en `abandonar()` lo evita en ese método, pero el patrón de capturar `_alta` en `initState` sigue siendo frágil.
- Al retomar, si el servidor rechaza la contraseña al final, el alta vuelve al paso 1 (comportamiento previo del alta normal) y hay que avanzar otra vez por los pasos (con los datos conservados).
- La prueba de vida repite la pose en curso al volver de segundo plano (lo ya capturado se conserva): si alguien sale muchas veces, rehace esa pose cada vez.

## Decisiones y ambigüedades
- **A1 — código fijo de correo en TEST.** Pablo pidió documentarlo «como el segundo factor que en TEST es 000000». Verificado en código: el código de correo se genera con `SecureRandom` en todos los perfiles (`VerificacionCorreoRepositorio.java:91`), y **el segundo factor tampoco es `000000`** desde F1.S3.M2 / PR #412 (`DesafioPorTipo.java:9-16`, `despliegue/TEST.md:87`). No se cambió nada. **Confirmar con Pablo** si quiere un código fijo de correo solo en TEST: es una decisión de seguridad (regla 90) que no corresponde tomar acá.
- **A2 — dónde se elige la contraseña al retomar.** Supuesto tomado: justo antes del contrato (último paso), para que confirmar el código lleve **directo** al paso pendiente, como pidió Pablo. El borrador nunca guarda la contraseña (ni el servidor ni el teléfono). Confirmar con Pablo.
- **Retomar sin borrador.** Si el correo confirma pero el servidor no tiene nada guardado, se vuelve al paso 1 con el correo ya confirmado y el aviso «No encontramos un registro a medias»; no se pide otro código.
- **Correo con cuenta.** Todo AP-CU01-03 sobre `correo` en el retomar se presenta como «ya tiene una cuenta → Iniciar sesión», incluidos estados como bloqueado o baja: el login es quien explica el estado de esa cuenta.
- **Sin cambio de backend ni de contrato OpenAPI** (F4).
