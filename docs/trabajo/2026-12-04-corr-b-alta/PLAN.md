# Plan — CORR-B: el alta no se traba, cámara cómoda y contraseña repetida

- Fecha: 2026-12-04 · Repos afectados: PasanakuBackend (monorepo, solo `apps/movil`) · Rama: `claude/corr-b-alta` desde `origin/dev`
- Predecesor: `2026-12-03-alta-retomar` (PR #586, en TestFlight 3). Plan maestro: `docs/trabajo/2026-12-04-correcciones-pre-build/PLAN.md` en `origin/claude/correcciones-pre-build` (H4, H5, H6; no se toca).
- Resultado observable: en TestFlight, una persona hace el alta de punta a punta sin quedar frente a «Tu sesión venció / se cerró»; la cámara de la prueba de vida y la del carnet muestran el cuadro sin estirar y con una guía que no obliga a pegar el teléfono a la cara; en el paso 1 y en la clave al final tiene que repetir la contraseña (las dos con ojo) y no avanza si no coinciden; el alta se ve más ordenada en claro y oscuro.
- Kill-test: con un token viejo en el almacén y la sesión anónima, pedir el código del correo; si la petición sale con `Authorization` y el servidor responde 401, H4 no está hecho.

## Alcance
- IN: `apps/movil/lib/dominio/cliente.dart`, `apps/movil/lib/proveedores/sesion.dart` (solo si la causa está ahí), `apps/movil/lib/pantallas/identidad/**`, `apps/movil/lib/infraestructura/camara_en_vivo_plugin.dart`, tests dirigidos en `apps/movil/test/**`, este directorio.
- OUT: billetera, recarga y cobro (CORR-A); traspaso y tienda de aliados (CORR-C); shell y navegación de escritorio (CORR-D); backend; plan maestro.
- Ambigüedades registradas:
  - AMB-B1 — «Tu sesión se cerró» vs «Tu sesión venció»: el texto exacto que vio Pablo no está capturado. Supuesto: es el 401 del alta (cualquiera de los dos mensajes sale de un 401). Confirmar con Pablo en TestFlight 4.
  - AMB-B2 — repetir la contraseña revierte la decisión del 2026-10-30 («una sola vez, con el ojo», `bloque_clave_de_cuenta.dart`). Pablo lo pide textualmente el 2026-12-04: manda el pedido nuevo. Se registra.
  - AMB-B3 — «muchísimo mejor»: sin maqueta nueva. Supuesto: pasada con el sistema de diseño existente (jerarquía, espaciado, tipografía, estados), sin librerías ni tokens nuevos.

## H4 — El alta no se traba con «Tu sesión se cerró»
**CA:** Dada una persona sin sesión en medio del alta, aunque el teléfono guarde un token viejo, cuando el alta llama al servidor, entonces la llamada sale sin credencial, el servidor la acepta y el alta sigue.
**DoD:** test en rojo antes y verde después; regresión de sesión/refresco en verde.
**Estado:** HECHO

### H4.S1 — Causa y corrección
**CA:** causa demostrada con evidencia (código + respuesta real de TEST) y corregida con test.
**DoD:** `evidencia/h4-causa.md` + tests.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H4.S1.M1 | Reproducir: sesión anónima + token sobrante → 401 en una ruta pública del alta | test en rojo | `flutter test test/identidad/alta_sin_credencial_sobrante_test.dart` → falla; `evidencia/h4-causa.md` | HECHO (rojo: `evidencia/h4-01-rojo.txt`, `Actual: ['Bearer viejo']`) |
| H4.S1.M2 | Corrección: sin sesión no se manda el token guardado ni se refresca (el sobrante se conserva: ver desvío en REPORTE) | test en verde + regresión de sesión | mismo test + `test/unidad/cliente_refresco_test.dart test/unidad/purga_de_sesion_test.dart test/unidad/guardian_de_sesion_test.dart` en verde | HECHO (`evidencia/h4-02-verde.txt` +18 PASS) |

## H5 — Cámara cómoda
**CA:** Dada la prueba de vida o la cámara del carnet, cuando se abre el visor, entonces la imagen conserva su proporción (no se estira para llenar la pantalla) y la guía no exige acercar el teléfono más de lo que el juez pide.
**DoD:** test de widget del visor; tests de cámara y prueba de vida en verde.
**Estado:** A MEDIAS (código y tests dirigidos en verde; goldens de Linux sin regenerar y sin teléfono)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H5.S1.M1 | Causa del «zoom» contra el plugin instalado (`camera 0.12.1`, `camera_avfoundation 0.10.3+1`, `camera_android_camerax 0.7.5+1`) | causa con archivo y línea | `evidencia/h5-causa.md` | HECHO (`evidencia/h5-causa.md`) |
| H5.S1.M2 | Visor con la proporción del sensor (contener, sin estirar) | el visor no ocupa una caja de otra proporción | `flutter test test/widget/visor_sin_aumento_test.dart` | HECHO (`evidencia/h5-h6-dirigidos-2.txt` +24) |
| H5.S1.M3 | Guías del tamaño que pide el juez (óvalo y carnet más chicos) | óvalo ≤ 62 % del ancho; carnet ≤ 76 % | mismo test + `test/widget/prueba_de_vida_test.dart test/widget/pantalla_camara_de_respaldo_test.dart` | HECHO (`evidencia/regresion-identidad-widget-unidad.txt`: pantalla_camara_de_respaldo y prueba_de_vida en verde; golden de silueta cambia a propósito, ver H7.S1.M2) |

## H6 — Contraseña repetida y alta más linda
**CA:** Dado el paso 1 o la clave al final, cuando la persona escribe la contraseña, entonces tiene que repetirla, puede mostrar u ocultar cada una, y si no coinciden no avanza y el error aparece en el campo «Repetí la contraseña».
**DoD:** test de widget; matriz de capturas 3 anchos × 2 temas mirada; `ui-quality-review` sin hallazgos Altos (bloqueantes).
**Estado:** A MEDIAS (H6.S1 hecho; goldens de Linux sin regenerar)

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H6.S1.M1 | «Repetí la contraseña» en el paso 1 y en `PasoClaveAlFinal` | no avanza si no coinciden; error en el campo | `flutter test test/identidad/repetir_contrasena_test.dart` | HECHO (`evidencia/h5-h6-dirigidos-2.txt` +24) |
| H6.S1.M2 | Pasada visual del alta con tokens existentes | cambios aplicados, sin literales | `dart analyze --fatal-infos` + `python3 ../../scripts/verificar_frontend.py movil` | HECHO (`evidencia/analisis-4.txt` No issues; `lint-movil.txt`: el chequeo de marcas pendientes da OK) |
| H6.S1.M3 | Matriz de capturas 3 × 2 mirada | 6 capturas por estado, miradas | `flutter test test/capturas/corr_b_alta_capturas_test.dart --update-goldens` | HECHO (`evidencia/capturas-2.txt` +24; PNG en `evidencia/capturas/`, miradas) |
| H6.S1.M4 | Autorrevisión `ui-quality-review` | sin bloqueantes | `evidencia/h6-revision-ui.md` | HECHO (`evidencia/h6-revision-ui.md`, 15/16 sin bloqueantes) |

## H8 — Código de correo fijo solo en TEST (agregado 2026-12-04, decisión P2 de Pablo vía la orquestadora)
**CA:** Dado identidad con el perfil `local`/`test` (TEST) y `CODIGO_CORREO_FIJO` cargada, cuando se pide el código del correo, entonces es ese valor; con `production`/`staging` es aleatorio aunque la variable esté cargada; el valor nunca está en el código, ni en logs, ni en respuestas.
**DoD:** `./gradlew :servicios:identidad:test --tests '*CodigoDeCorreoPorPerfilTest'` en verde con `flock /tmp/pasanaku-gradle.lock`; `despliegue/TEST.md` documentado; compose regenerado.
**Estado:** HECHO
- Mecanismo: identidad ya distingue TEST por perfil (TEST corre `PERFIL_SPRING=local`, `despliegue/TEST.md`; nucleo-financiero y aportes usan `@Profile("local","test")` para sus dobles). Se usa el mismo: el bean fijo solo existe con `local`/`test`.
- Decisión registrada: la orquestadora pidió «mismo patrón que `GuardiaDeRecargaDePrueba`» (que impide arrancar) y a la vez «con production la propiedad no tiene efecto». Se eligió lo segundo (degradar a aleatorio), que es lo que pide el test explícito.

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H8.S1.M1 | Generador de código por perfil + variable `CODIGO_CORREO_FIJO` + TEST.md | production aleatorio; local con variable = fijo; valor inválido no arranca | `./gradlew :servicios:identidad:test --tests '*CodigoDeCorreoPorPerfilTest'` → 4/4 PASS (`evidencia/h8-identidad-codigo-fijo.txt`); testBarrido + spotlessCheck PASS | HECHO |

## H9 — Correcciones de REV-B (FAIL del #590, `REVISION.md` en `origin/claude/rev-b-alta`)
**CA:** Los hallazgos R-B-01 a R-B-07 quedan corregidos o declarados con evidencia; el PR vuelve a verde.
**DoD:** tests dirigidos y goldens de Linux en verde; `gh pr checks 590`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H9.S1.M1 | R-B-04: sacar el JWT literal de `h4-causa.md` (gitleaks) | sin `Bearer ey…` en la rama | `grep -rn "Bearer ey" docs/trabajo/2026-12-04-corr-b-alta` → nada | HECHO (`h4-causa.md` con `$TOKEN_INVALIDO`) |
| H9.S1.M2 | R-B-03: el código fijo no se activa con ningún perfil productivo combinado; WARN sin valor | `production,local` → aleatorio | `CodigoDeCorreoPorPerfilTest` (perfiles combinados + WARN) | HECHO (`h9-rb03-identidad.txt`: 6 tests, 0 fallas; `h9-rb03-barrido.txt`) |
| H9.S1.M3 | R-B-07: con código fijo no se manda el correo | `seEnviaPorCorreo()` falso en el fijo | mismo test | HECHO (mismo test: `seEnviaPorCorreo()` falso con el fijo) |
| H9.S1.M4 | R-B-01: con sesión ACTIVA, un refresco que no llega al servidor (red caída, app suspendida, sin plazo) cerraba la sesión con «Tu sesión se cerró» | rojo antes; después la sesión sigue y el error es de red | `flutter test test/identidad/refresco_sin_respuesta_test.dart` | HECHO (rojo `h9-rb01-rojo.txt`; verde `h9-dirigidos.txt` +38; retomar `h9-rb01-retomar.txt` +6) |
| H9.S1.M5 | R-B-01: ciclo real de tokens contra TEST | refresco válido rota; inválido 401 | `curl` sin tokens en la evidencia | HECHO — 2026-12-07, contra TEST con la cuenta sintética SINT-E2E-A (clave + TOTP, credenciales solo en el VPS): login ANDROID 200; refrescar con el refresco válido 200 con acceso y refresco nuevos (rota=True); el acceso nuevo da 200; reuso del refresco rotado a los 15 s (fuera de la gracia de 10 s) 401 AP-SES-01 y revoca la familia (el refresco nuevo pasa a 401); refresco inventado 401. Sin tokens en la evidencia (`evidencia/h9-rb01-ciclo-real-test.txt`) |
| H9.S1.M6 | R-B-05: cada ojo con su nombre accesible | dos nombres distintos | `repetir_contrasena_test.dart` | HECHO (`h9-dirigidos.txt`) |
| H9.S1.M7 | R-B-06: visor según la orientación aplicada | apaisado → caja apaisada | `visor_sin_aumento_test.dart` | HECHO (`h9-dirigidos.txt`) |
| H9.S1.M8 | R-B-02: goldens regenerados en Linux y mirados | 0 fallas sin `--update-goldens` | `docker run … pasanaku-flutter-linux:3.44.8 flutter test <goldens>` | HECHO (`h9-goldens-linux-update.txt` +48; `h9-goldens-linux-verificacion.txt` sin update: +783, 0 fallas) |
| H9.S1.M9 | REPORTE actualizado y `gh pr checks 590` | checks revisados | `gh pr checks 590` | HECHO (run 47256327146 sobre `8e7ffdadd`: todos los checks en verde, incluidos Frontend, App — goldens (Linux) y secretos; los dos de iOS (macOS) seguían corriendo) |

## H10 — Pasada 2 de REV-B (FAIL: R-B-09, R-B-10, R-B-11, R-B-12)
**CA:** Salir de «Verificar identidad» no lanza; las fotos de identidad se borran en todo cierre de sesión y al arrancar; solo un rechazo explícito del refresco cierra la sesión; el código fijo solo con perfiles `local`/`test`.
**DoD:** tests dirigidos en verde; `gh pr checks 590` sin rojos propios.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H10.S1.M1 | R-B-09: sin `ref` en `dispose` de `PantallaVerificarIdentidad` | montar y desmontar no lanza; con sesión, `abandonar()` corre | `flutter test test/identidad/verificar_identidad_desmontaje_test.dart` | HECHO (`verificar_identidad_desmontaje_test` en `h10-dirigidos-2.txt` +21; el rojo lo reprodujo REV-B en `p2-r09-dispose-head.txt`) |
| H10.S1.M2 | R-B-10: fotos de identidad borradas en todo cierre de sesión y al arrancar (registro persistente de rutas) | cierre voluntario, tope y revocación las borran; las sueltas se borran al arrancar | `flutter test test/identidad/fotos_de_identidad_test.dart` | HECHO (`fotos_de_identidad_test` en `h10-dirigidos-2.txt`) |
| H10.S1.M3 | R-B-11: el refresco solo cierra con 401/403 o `AP-CU04-08`; 429 y 5xx son transitorios | un test por código | `flutter test test/identidad/refresco_sin_respuesta_test.dart` | HECHO (`refresco_sin_respuesta_test` y `cliente_refresco_test`: `h10-dirigidos-2.txt`, `h10-cliente-refresco.txt` +411) |
| H10.S1.M4 | R-B-12: perfiles en lista blanca sin distinguir mayúsculas; test de que con el fijo no se manda el correo | `PRODUCTION,local`, `produccion,local` → aleatorio; envío probado | `./gradlew :servicios:identidad:test --tests '*CodigoDeCorreoPorPerfilTest' --tests '*SolicitarVerificacionCorreoTest'` | HECHO (`h10-identidad.txt`: CodigoDeCorreoPorPerfilTest 6/6, SolicitarVerificacionCorreoTest 2/2; `h10-identidad-barrido.txt`) |
| H10.S1.M5 | Checks del PR | sin rojos propios | `gh pr checks 590` | HECHO (run 47266668491: sin rojos propios; Release iOS rojo también en `dev`, run 47259803579) |

## H11 — Pasada 3 de REV-B (R-B-14, R-B-15, R-B-16)
**CA:** Las fotos de identidad se borran en el mismo cierre de sesión (cualquier motivo), sin depender de que algo lea el alta; `AP-CU04-08` no cierra la sesión; una foto que no se pudo borrar queda anotada para reintentar.
**DoD:** tests dirigidos en verde; `gh pr checks 590`.
**Estado:** HECHO

| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H11.S1.M1 | R-B-14: el cierre de sesión dispara el borrado (oyente de `Sesion` en `fotosDeIdentidadProvider`) | cerrar → el archivo no existe, sin leer `altaProvider` | `flutter test test/identidad/fotos_de_identidad_test.dart` | HECHO (`fotos_de_identidad_test` sin leer el alta tras el cierre: `h11-dirigidos.txt` +23) |
| H11.S1.M2 | R-B-15: `AP-CU04-08` es transitorio | 422 `AP-CU04-08` no cierra | `flutter test test/identidad/refresco_sin_respuesta_test.dart` | HECHO (`refresco_sin_respuesta_test`: 422 AP-CU04-08 no cierra; `h11-dirigidos.txt`) |
| H11.S1.M3 | R-B-16: un borrado fallido queda en el registro | la ruta sigue anotada y el arranque siguiente la borra | `fotos_de_identidad_test.dart` | HECHO (`fotos_de_identidad_test` R-B-16; `h11-dirigidos.txt`) |
| H11.S1.M4 | Checks del PR | sin rojos propios | `gh pr checks 590` | HECHO — 2026-12-07: sin rojos propios. El único rojo (Release iOS, job 145098442658) es ENVIRONMENT por la firma del log: XCUIAutomation no obtuvo la «background assertion» del simulador al lanzar la app («Timed out while acquiring background assertion»), antes de construir la suite; no se reprodujo en 11 corridas posteriores de Release iOS sobre código que contiene #590 (`evidencia/h11-s1-m4-clasificacion.txt`) |

## H7 — Cierre
| ID | Microtarea | CA (binario) | DoD (comando de verificación) | Estado |
|---|---|---|---|---|
| H7.S1.M1 | Lint, análisis y regresión dirigida de identidad | todo en verde | `dart analyze --fatal-infos`, `yarn lint` (movil), `flutter test test/identidad test/widget` | HECHO (`lint-movil.txt`, `analisis-4.txt`, `regresion-identidad-widget-unidad.txt` +901 −15: las 15 son comparaciones golden de Linux corridas en Mac) |
| H7.S1.M2 | Goldens tocados regenerados en Linux | `+N: All tests passed` en Linux | `docker run … pasanaku-flutter-linux:3.44.8 flutter test --update-goldens …` | HECHO (vía H9.S1.M8) |
| H7.S1.M3 | PR a `dev` (sin merge) | PR abierto | `gh pr view` | HECHO (#590) |

## Riesgos y bloqueos previstos
| Riesgo | Impacto | Mitigación |
|---|---|---|
| Sin teléfono: cámara y keychain reales no se pueden ejercitar | H4/H5 quedan en `TESTED`, no `VERIFIED` | Doble declarado (regla 65) en tres niveles; lista de pruebas para Pablo |
| Docker local caído (no hay goldens de Linux) | goldens tocados sin regenerar | declararlo; regenerar cuando vuelva |
| Mac compartida con 3 ejecutoras | builds lentos | `flock` por herramienta, solo tests dirigidos |
