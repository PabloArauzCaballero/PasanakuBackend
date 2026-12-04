# Revisión REV-B — PR #590 (`claude/corr-b-alta` → `dev`)

> **VEREDICTO: FAIL — 0 Bloqueantes · 2 Altas · 2 Medias · 3 Bajas.**

- Fecha: 2026-12-03 (hora de la Mac) · Revisora: REV-B (no escribió el código) · Base: `origin/dev`
  · Cabeza revisada: `7ee94dc64`
- Alcance: H4 (alta trabada), H5 (cámara), H6 (contraseña repetida y rediseño), P2 (código de correo
  fijo en TEST), regresión de identidad y alta.
- Evidencia propia en [`evidencia-rev/`](./evidencia-rev/). No se tocó código: las pruebas temporales
  de la revisora se borraron después de correrlas.
- Nota: el `REPORTE.md` que el commit `7ee94dc64` («reporte del trabajo») dice agregar **no está en
  la rama**: ese commit solo cambia una línea del `PLAN.md` (`git show --stat 7ee94dc64`). Ver R-B-08.

## Hallazgos

### R-B-01 — Alta — La causa de H4 no explica el síntoma literal «Tu sesión se cerró»

- **Qué pasa.** El texto «Tu sesión se cerró.» existe en un solo lugar:
  `apps/movil/lib/pantallas/identidad/avisos_de_sesion.dart:29`, y solo aparece cuando
  `Sesion.tomarMotivoDeSalida()` devuelve `MotivoDeSalida.cerrada`
  (`pantalla_sesion.dart:59`). Ese motivo solo se fija si la sesión **no** es anónima:
  `Sesion.cerrar` sale sin hacer nada con la sesión anónima (`apps/movil/lib/proveedores/sesion.dart:117`).
  La causa que demostró la ejecutora (sesión anónima + token sobrante + 401 de una ruta pública)
  produce otro texto, en la pantalla del alta: «Tu sesión venció. Volvé a ingresar.»
  (`apps/movil/lib/dominio/errores.dart:131`). La propia prueba de la ejecutora lo confirma: el motivo
  `cerrada` solo sale con **sesión activa** y refresco revocado
  (`apps/movil/test/identidad/alta_sin_credencial_sobrante_test.dart:212-226`).
- **Consecuencia.** Si Pablo leyó literalmente «Tu sesión se cerró», su teléfono tenía una sesión
  **activa** que se cerró por un 401 con refresco fallido (`apps/movil/lib/dominio/cliente.dart:137-139`
  y `:146-147`). Ese camino el PR lo deja intacto (con sesión activa «nada cambia», línea 115). Caminos
  del alta que corren con sesión activa: `/registro/camara`, `/registro/subida`, `/registro/estado`
  son rutas `publica`, no `soloSinSesion` (`apps/movil/lib/navegacion/acceso_a_rutas.dart:34-44`), y la
  verificación desde adentro de la app usa la misma cámara y la misma subida
  (`pantalla_subida_del_expediente.dart:163-169`). El arreglo de H4 es correcto para lo que cubre,
  pero BR-07 puede seguir abierto.
- **Reproducción.** Leer las tres líneas citadas. `h4-causa.md` («No demostrado») ya admite que el
  mecanismo no se observó en el teléfono.
- **Qué corregir.** Confirmar con Pablo el texto exacto y la pantalla (¿alerta roja en el alta o
  aviso azul en «Ingresar»?). Si es el aviso azul, reproducir con sesión activa (verificación desde
  adentro, subida del expediente, vuelta de segundo plano con el acceso vencido) y encontrar por qué
  falla el refresco. Hasta entonces BR-07 no puede pasar a cerrado; H4 queda como «arreglo de un
  camino real, no demostrado que sea el de Pablo».

### R-B-02 — Alta — Goldens no regenerados: el CI de la PR está en rojo y el de goldens va a fallar

- **Qué pasa.** El PR cambia la silueta (78 % → 62 %, `silueta_de_cara.dart:93`), la guía del carnet
  (74 %) y el ancho del alta (560 dp), y **no commitea ninguna imagen** (`git diff --name-only
  origin/dev...HEAD | grep -c png` → 0). La ejecutora declaró los 15 goldens rojos como «de Linux
  comparados en la Mac». 14 lo son; **uno no**:
  - `test/widget/silueta_de_cara_test.dart` **pasa** en la Mac con el `lib` de `dev` y **falla** con el
    del PR (2,56–3,03 %). En el CI (Linux) es exactamente el único rojo del job Frontend: «1165 tests
    passed, 1 failed» (`evidencia-rev/ci-pr590.txt`).
  - `App — goldens (Linux)` quedó `skipping` porque depende del Frontend en verde. Cuando corra, va a
    fallar: en la Mac, con el mismo ruido de plataforma de base, `h10_alta_cuenta` a 600 dp pasa de
    5,35 % a 24,66 % y `h10_camara` de 1,2–2,5 % a 9,1–9,9 % (`evidencia-rev/goldens-alta-pr-vs-dev.txt`).
    La ejecutora vio 58 rojos en `test/goldens` (`evidencia/goldens-tocados-mac.txt`) y no los separó.
- **Reproducción.** `git checkout origin/dev -- apps/movil/lib && flutter test test/widget/silueta_de_cara_test.dart`
  → pasa; `git checkout HEAD -- apps/movil/lib` y lo mismo → falla. Salidas en
  `evidencia-rev/goldens-base-dev-lib.txt` y `evidencia-rev/goldens-head.txt`.
- **Qué corregir.** Regenerar en `pasanaku-flutter-linux:3.44.8` con `--update-goldens` (como manda la
  casa; nunca en la Mac) `test/widget/silueta_de_cara_test.dart` y todo `test/goldens` del alta y la
  cámara, **mirar** las imágenes nuevas, commitearlas, y esperar en verde Frontend y App — goldens.

### R-B-03 — Media — El código fijo puede activarse con un perfil productivo

- **Qué pasa.** El guardia es solo de perfil: `@Profile({"local", "test"})` y
  `@Profile("!local & !test")` (`ConfiguracionDeCodigoDeCorreo.java:27` y `:34`).
  1. Con `SPRING_PROFILES_ACTIVE=production,local` y la variable cargada, el bean es
     **`CodigoDeCorreoFijo`** (demostrado, `evidencia-rev/p2-perfil-combinado.txt`). No hay prueba de
     perfiles combinados en `CodigoDeCorreoPorPerfilTest`.
  2. Hoy el stack **no puede** correr con `production` (`despliegue/TEST.md:510-512`:
     `nucleo-financiero` no arranca) y un único `PERFIL_SPRING` alimenta a todos los servicios
     (`docker-compose.coolify.yml:70` y siguientes). Un primer entorno productivo levantado con este
     compose correría con `local`, y entonces lo único que separa producción del código fijo es que
     nadie copie `CODIGO_CORREO_FIJO` al clonar el entorno de Coolify.
  3. Al arrancar no queda ningún aviso de que el código fijo está activo (ni WARN sin el valor).
- Lo que **sí** está bien: el valor se valida (seis dígitos, sin eco en el error), `toString()` lo
  enmascara, se guarda con HMAC (`proteccion.hashCodigo`, `VerificacionCorreoRepositorio.java`, sin
  texto plano), no se loguea, y en `production`/`staging` solos sale de `SecureRandom` (4 pruebas en
  verde en la misma corrida).
- **Qué corregir.** Excluir explícitamente lo productivo: `@Profile("(local | test) & !production & !staging")`
  y el inverso para el aleatorio, o mejor un `GuardiaDe…` que **impida arrancar** si hay código fijo
  con cualquier perfil productivo (patrón `GuardiaDeRecargaDePrueba`); WARN al arrancar con el fijo
  activo (sin el valor); prueba con `production,local`.

### R-B-04 — Media — gitleaks en rojo por la evidencia de la ejecutora

- `Dependencias, secretos e imagen` falla: `RuleID: curl-auth-header`,
  `docs/trabajo/2026-12-04-corr-b-alta/evidencia/h4-causa.md:15` (el `curl -H "Authorization: Bearer …"`
  con el JWT sintético). No es una credencial real, pero el gate está en rojo y la PR no se puede mergear.
- **Qué corregir.** Reemplazar el token literal por un marcador (`$TOKEN_INVALIDO`), como en
  `evidencia-rev/h4-curl-test.txt`, o agregar la huella al `.gitleaksignore` con justificación.

### R-B-05 — Baja — Los dos ojos tienen el mismo nombre accesible

- `CampoContrasena` usa `tooltip: 'Mostrar contraseña'` fijo (`packages/diseno_flutter/lib/atomos/campo_contrasena.dart:57`);
  con dos campos, el lector de pantalla anuncia dos botones idénticos. La prueba lo fija en vez de
  evitarlo: `find.byTooltip('Mostrar contraseña'), findsNWidgets(2)` (`repetir_contrasena_test.dart:127`).
- **Qué corregir.** Nombre que incluya la etiqueta del campo («Mostrar Repetí la contraseña» o un
  parámetro `nombreDelOjo`). Toca el átomo compartido: decisión de diseño, no de este PR.

### R-B-06 — Baja — El visor asume vertical aunque la app admite apaisado

- `proporcionVertical` siempre devuelve corto/largo (`apps/movil/lib/infraestructura/visor_sin_aumento.dart:33-37`),
  pero `Info.plist:71-76` admite `LandscapeLeft/Right` y `CameraPreview` (`camera 0.12.1`,
  `camera_preview.dart:28-31`) usa la proporción apaisada al girar: la vista queda en una caja 9:16
  con otra caja 16:9 adentro (diminuta). Además la guía se pinta sobre todo el `Stack`, no sobre el
  visor: su encaje con lo que ve el juez depende de que el visor llene el ancho.
- Verificado y **bien**: en vertical la proporción del visor coincide con la de `CameraPreview`
  (`1 / aspectRatio`) en iOS y Android; `camera_android_camerax 0.7.5+1` con `veryHigh` pide 16:9
  a preview y captura; el juez sigue aceptando con la guía nueva (óvalo ≈ 39 % del ancho ≥
  `anchoMinimoDeFrente = 0.28`, `juez_de_pose.dart:50`; centro dentro de ±0,22 en un iPhone de
  393 × 759 con franjas de 30 px); la calidad del carnet no depende del tamaño del marco
  (`calidad_de_captura.dart:20-25`).
- **Qué corregir.** Bloquear la orientación en las pantallas de cámara o calcular la proporción según
  la orientación aplicada.

### R-B-07 — Baja — En TEST el código fijo se manda por correo a cualquier casilla

- El correo con el código se sigue enviando (`despliegue/TEST.md`, sección nueva). Con «cualquier
  correo», TEST escribe a direcciones de terceros, y quien reciba un correo de TEST conoce el código
  que confirma **cualquier** correo en TEST (URL pública). Es lo que pidió Pablo (P2), pero conviene
  no enviar el correo cuando el código es fijo, o declarar el riesgo aceptado.

### R-B-08 — Baja — Falta el `REPORTE.md` de la ejecutora

- El commit `7ee94dc64 docs(corr-b): reporte del trabajo` solo toca `PLAN.md`; no hay `REPORTE.md` en
  `docs/trabajo/2026-12-04-corr-b-alta/` (regla 40). Escribirlo con el avance en la primera línea.

## Verificado sin hallazgo

- **H4, sin regresión de la sesión real.** Con sesión activa o `desconocida` se sigue mandando el
  token (`cliente.dart:115`); el refresco, la purga, el guardián, el candado biométrico y el tope de
  8 h tienen sus pruebas en verde en la corrida de abajo (`cliente_refresco_test`,
  `refrescador_compartido_test`, `purga_de_sesion_test`, `guardian_de_sesion_test`,
  `capa_de_bloqueo_*`, `tope_de_sesion_test`, `cierre_de_sesion_test`). El MFA no depende del token
  en anónima (el token solo nace en `Sesion.abrir`, `cu04_autenticar.dart:91`). Sesión que pasa de
  anónima a activa en vuelo: `onError` mira el estado al momento del error y el reintento
  (`_dio.fetch`) vuelve a pasar por `onRequest`, que ya pone el token. El `tope_de_sesion` cierra con
  `caducada`, no con `cerrada`. Las rutas del alta y del retomar son `@Publico`.
- **401 de ruta pública con bearer inválido**, reproducido contra TEST (`evidencia-rev/h4-curl-test.txt`).
- **H6.** No avanza si no coinciden ni si la repetición está vacía, sin pedidos al servidor
  (`paso_cuenta.dart` y `paso_clave_al_final.dart`; `repetir_contrasena_test.dart:130-170`); el error va
  en el campo «Repetí la contraseña» por el `Campo` compartido (error → hint semántico); lo escrito
  queda en los controladores; foco al campo con error.

## Regresión (Mac, `flutter test test/identidad test/widget test/unidad test/navegacion`)

```text
01:24 +901 -15: Some tests failed.
```

| Rojo | Clase | Prueba |
|---|---|---|
| 14 | `ENVIRONMENT` (referencias de Linux comparadas en la Mac): fallan igual con el `lib` de `dev` | `motivo_de_salida_en_ingreso` ×2, `h4_ci_icono_visual`, `componentes_de_fase`, `nota_de_custodia_visible` ×6, `paso_capturas` ×2, `pautas_publicas_golden`, `ilustracion_de_pauta_golden` |
| 1 | **`PRODUCT_BUG` de referencias (R-B-02)**: pasa con `dev`, falla con el PR, y falla en el CI de Linux | `silueta_de_cara_test: golden de las tres poses` |

Las pruebas dirigidas del PR (`alta_sin_credencial_sobrante`, `repetir_contrasena`, `visor_sin_aumento`,
`paso_contrasena`, `retomar_alta`) están en verde en esa misma corrida. Backend:
`CodigoDeCorreoPorPerfilTest` 4/4 en verde (`:servicios:identidad:test -x generateJooq`).

## Evidencia (`evidencia-rev/`)

| Archivo | Qué muestra |
|---|---|
| `regresion-head.txt` | Los 15 rojos de la regresión con el PR, clasificados golden/otro |
| `goldens-head.txt` / `goldens-base-dev-lib.txt` | Diferencias por golden con el PR y con el `lib` de `dev` (la silueta solo falla con el PR) |
| `goldens-alta-pr-vs-dev.txt` | `h10_alta_cuenta` y `h10_camara`: PR vs `dev`, mismo equipo |
| `ci-pr590.txt` | CI de la PR: Frontend rojo por la silueta; gitleaks rojo por `h4-causa.md:15` |
| `p2-perfil-combinado.txt` | `production,local` + variable ⇒ `CodigoDeCorreoFijo` (prueba temporal, no commiteada) |
| `h4-curl-test.txt` | 200 sin token / 401 con bearer inválido / 400 sin token en TEST |

## No cubierto

- Nada en un teléfono real ni en simulador (sin dispositivo; Docker colgado): ni el alta con un token
  sobrante, ni la cámara en iOS/Android, ni el apaisado de R-B-06.
- No se corrió `test/goldens` completo ni en Linux; solo `h10_alta_cuenta` y `h10_camara` en la Mac,
  contra la base de `dev`.
- Para compilar en este worktree se copiaron artefactos generados e ignorados por git (jOOQ de
  identidad, clientes Dart y `tokens.dart`) del worktree de la ejecutora, que está en la misma rama.

## Qué corregir para pasar

1. R-B-02: regenerar en Linux y commitear las referencias de la silueta, `h10_alta_*` y `h10_camara`;
   Frontend y App — goldens en verde.
2. R-B-04: sacar el bearer literal de `h4-causa.md`.
3. R-B-03: excluir perfiles productivos en cualquier combinación (o impedir el arranque), WARN al
   arrancar, prueba con `production,local`.
4. R-B-01: confirmar con Pablo el texto y la pantalla; si fue el aviso azul, reproducir el camino con
   sesión activa antes de dar BR-07 por cerrado.
5. R-B-08: escribir el `REPORTE.md`. Las Bajas (R-B-05..07) pueden quedar como deuda declarada.

---

# Pasada 2 — cabeza `eed44b0bc`

> **VEREDICTO PASADA 2: FAIL — 0 Bloqueantes · 2 Altas · 1 Media · 2 Bajas.**

- Fecha: 2026-12-03 (hora de la Mac). Revisado: `7ee94dc64..eed44b0bc` (8 commits) más el merge con
  `origin/dev` `34d195f1c` (Kong #574 y web de escritorio #589).
- **Merge con `dev`: limpio.** `git merge-tree --write-tree origin/dev HEAD` → `8051e3ff6` sin
  conflictos. GitHub dice `MERGEABLE`. Después del merge, `scripts/generar_compose.py --coolify` no
  cambia nada (sigue `CODIGO_CORREO_FIJO`).
- CI: en `8e7ffdadd` están en verde Frontend, App — goldens (Linux), Dependencias/secretos (gitleaks)
  y los cinco corredores. «App — navegación en simulador iOS» quedó `cancelled`. En `eed44b0bc` el CI
  estaba `pending` al revisar.

## Estado de los hallazgos de la pasada 1

| ID | Estado | Evidencia |
|---|---|---|
| R-B-01 | **A medias** (ver R-B-09, R-B-10 y R-B-11) | El rojo y el verde se reproducen: `refresco_sin_respuesta_test` falla con `cliente.dart`/`refrescador.dart` de `7ee94dc64` (`Expected: true, Actual: <false>`) y pasa con HEAD (`p2-r01-rojo-7ee94dc64.txt`, `p2-r11-refresco-5xx.txt`). Una sesión revocada de verdad (401 al refrescar) se sigue cerrando. No hay bucle: el reintento lleva la marca `reintentada` y cada petición intenta un solo refresco. |
| R-B-02 | Cerrado | Silueta, `h10_alta_*` y `h10_camara` regenerados en Linux; CI de goldens en verde. Miré cuatro (silueta oscura izquierda, cuenta vacía 600 claro, cámara concedida 360 claro, alta oscura paso 1): óvalo más chico centrado, dos campos de contraseña cada uno con su ojo, carnet al 74 %, sin cortes ni superposiciones. En la regresión con `dev` mergeado la silueta pasa en la Mac. |
| R-B-03 | Cerrado (queda R-B-12, Baja) | Barrido de 17 combinaciones (`p2-r03-perfiles.txt`): `production,local`, `local,production`, `test,staging`, `local,test,prod`, `staging,test` → aleatorio y con correo. Fijo solo con `local`, `test` o `local,test`. `CodigoDeCorreoPorPerfilTest`: 6/6. Hay WARN sin el valor. |
| R-B-04 | Cerrado | La entrada de `.gitleaksignore` es una sola huella, `e8d828979…:docs/trabajo/2026-12-04-corr-b-alta/evidencia/h4-causa.md:curl-auth-header:15`: commit, archivo, regla y línea. No silencia nada más. El archivo ya usa `$TOKEN_INVALIDO`. |
| R-B-05 | Cerrado | Cada ojo nombra su campo (`campo_contrasena.dart`). |
| R-B-06 | Cerrado | El visor calcula la proporción según la orientación (`visor_sin_aumento.dart`, prueba nueva). |
| R-B-07 | Cerrado | Con el fijo, `seEnviaPorCorreo()` es `false` y `SolicitarVerificacionCorreo` no manda el correo. **En `production` no puede pasar**: `CodigoDeCorreoFijo` es `final` y package-private, y su único `new` es el de `ConfiguracionDeCodigoDeCorreo.java:52`, detrás de `permitido`; con perfil productivo sale `CodigoDeCorreoAleatorio`, que hereda `seEnviaPorCorreo() = true`. Ver R-B-12 por la prueba que falta. |
| R-B-08 | Cerrado | `REPORTE.md` presente. |

## Hallazgos nuevos

### R-B-09 — Alta — Salir de «Verificar identidad» lanza en `dispose` y las fotos del carnet no se borran

- `pantalla_verificar_identidad.dart:57` (en `eed44b0bc`) hace `ref.read(sesionProvider)` dentro de
  `dispose()`. En `flutter_riverpod 3.4.3`, `ref.read` llama `_assertNotDisposed()`
  (`consumer.dart:561-562`), que lanza si `!context.mounted`. En `dispose`, el elemento ya está
  desmontado: `Element.unmount` pone `_widget = null` antes de llamar a `state.dispose()`
  (`framework.dart:4863` y `:6029-6030`).
- **Efecto.** Toda salida de la pantalla lanza `StateError`. No se llega a `_alta.abandonar()` ni a
  `super.dispose()`, así que **las fotos del carnet y la selfie quedan en el teléfono** (regla 90.2) y
  el error llega al monitoreo. Es una regresión del PR: con el archivo de `7ee94dc64` la misma prueba
  pasa.
- **Reproducción** (prueba temporal, copiada en `evidencia-rev/p2-prueba-temporal-dispose.dart.txt`):
  montar `PantallaVerificarIdentidad` con sesión activa y desmontarla.
  `p2-r09-dispose-head.txt`: `Bad state: Using "ref" when a widget is about to or has been unmounted is unsafe.`
  `p2-r09-dispose-7ee94dc64.txt`: `All tests passed!`.
- **Por qué no lo vio nadie.** Ninguna prueba monta y desmonta esta pantalla. `verificacion_retomada_test`
  prueba solo el notifier.
- **Corregir.** Guardar la `Sesion` en un campo en `initState`, como ya se hace con `_alta`, y agregar
  una prueba de widget que desmonte la pantalla en los dos casos: con sesión, que borra las fotos, y
  con la sesión caída, que las conserva.

### R-B-10 — Media — Las fotos de identidad sobreviven a cualquier cierre de sesión, incluso el voluntario

- El dispose de la pantalla, una vez arreglado R-B-09, trata como «sesión caída» **todo** estado no
  activo: el «Cerrar sesión» voluntario, el tope de 8 h y «Entrar con mi contraseña» desde el candado.
  En todos esos casos no borra. `ResguardoDeVerificacion` guarda las rutas en memoria
  (`resguardo_de_verificacion.dart:21-27`) y solo las borra si entra **otra** persona (`:37`).
  `inicial(null)` no las toca (`:33`). `Sesion._borrarTokens` (la purga) no las incluye.
- **Efecto.** Después de que la persona cierra sesión, el anverso y el reverso del carnet y las selfies
  quedan en el directorio temporal. Si la app se mata, se pierde la referencia en memoria y **los
  archivos quedan huérfanos** (el comentario «matar la app lo borra» vale para la memoria, no para el
  disco).
- **Corregir.** Conservar solo ante un cierre **no voluntario** (`MotivoDeSalida.cerrada` por rechazo
  o `caducada`, a decidir) y borrar en el cierre voluntario. Sumar la limpieza de esas rutas a la
  purga del cierre, o una limpieza de huérfanos al arrancar.

### R-B-11 — Alta — Un 5xx o un 429 del gateway al refrescar sigue cerrando la sesión

- `refrescador.dart:52`: toda respuesta HTTP cuenta como `rechazado`, y eso cierra con «Tu sesión se
  cerró» (`cliente.dart:156`). Un 502, 503 o 504 del gateway (Kong entró en `dev` con el #574) o un
  429 no son rechazos del refresco: son la misma clase de falla que R-B-01 dice corregir, ahora
  detrás del gateway.
- **Reproducción** (prueba temporal en `evidencia-rev/p2-prueba-temporal-refresco-5xx.dart.txt`;
  salida en `p2-r11-refresco-5xx.txt`):
  `REVB refresco 502 -> activa=false`, `503 -> false`, `504 -> false`, `429 -> false`.
- **Corregir.** Cerrar solo ante un rechazo explícito del refresco (401/403, o el código `AP-CU04-08`
  del contrato). 5xx, 429 y los sin respuesta → error reintentable. Agregar estos casos a
  `refresco_sin_respuesta_test` (nivel límite).

### R-B-12 — Baja — Restos de P2

- El bloqueo es por nombre exacto: `PRODUCTION,local`, `Production,local` y `produccion,local`
  activan el fijo (`p2-r03-perfiles.txt`). No cargan `application-production.yml`, así que no son
  producción real, pero vale una lista blanca (`local`/`test` y **ningún otro perfil**) en vez de una
  negra.
- Sigue el residuo estructural: hoy un despliegue productivo tendría que correr con `local`
  (`despliegue/TEST.md:511`).
- No hay prueba de que `SolicitarVerificacionCorreo` **no** llame a `correo.enviarCodigo` con el fijo
  ni de que **sí** lo llame con el aleatorio. Solo se prueba el flag del generador.

### R-B-13 — Baja — CI de la cabeza final

- En `eed44b0bc` el CI estaba `pending` y en `8e7ffdadd` «App — navegación en simulador iOS» quedó
  `cancelled`. Mergear con la corrida de la cabeza final en verde.

## Regresión con `dev` mergeado (local, sin push)

```text
$ git merge origin/dev && flutter test test/identidad test/widget test/unidad test/navegacion --timeout 60s
01:34 +950 -19: Some tests failed.
```

19 rojos = **14 goldens de Linux comparados en la Mac**: el mismo conjunto que falla con el `lib` de
`dev` en la pasada 1 (`motivo_de_salida_en_ingreso` ×2, `h4_ci_icono_visual`, `componentes_de_fase`,
`nota_de_custodia_visible` ×6, `paso_capturas` ×2, `pautas_publicas_golden`,
`ilustracion_de_pauta_golden`). Los otros **5 son las pruebas temporales de la revisora** (R-B-09 ×1,
R-B-11 ×4). Fuera de eso no hay rojos. Sesión real, candado, MFA y tope de 8 h están en verde:
`guardian_de_sesion`, `capa_de_bloqueo_*`, `pantalla_mfa`, `tope_de_sesion`, `purga_de_sesion`,
`cliente_refresco`, `refrescador_compartido` y `cierre_de_sesion`. Pasan las dirigidas del PR
(`refresco_sin_respuesta`, `verificacion_retomada`, `repetir_contrasena`, `visor_sin_aumento`) y la
silueta. Salida: `evidencia-rev/p2-regresion-merge-dev.txt`.

## No cubierto (pasada 2)

- Nada en teléfono ni en simulador. Los 5xx de Kong no se observaron contra TEST: solo con el doble
  de la prueba temporal.
- Para compilar se reusaron los generados de la pasada 1 (jOOQ, clientes Dart y `tokens.dart`). `dev`
  no cambia `openapi`, `packages/tokens` ni `pubspec`.

## Qué corregir para pasar

1. R-B-09: no usar `ref` en `dispose`; prueba de widget de desmontaje.
2. R-B-11: cerrar la sesión solo con un rechazo explícito del refresco; 5xx y 429 reintentables, con
   prueba.
3. R-B-10: borrar las fotos en el cierre voluntario, y limpiar en la purga o al arrancar.
4. Bajas R-B-12 y R-B-13: lista blanca de perfiles, prueba del no-envío y CI de la cabeza final en verde.

---

# Pasada 3 — cabeza `60e2d7165`

> **VEREDICTO PASADA 3: FAIL — 0 Bloqueantes · 0 Altas · 1 Media (R-B-14) · 3 Bajas.**

- Fecha: 2026-12-04. Revisado: `eed44b0bc..60e2d7165` (3 commits).
- **Merge con `dev` `f590d2e29`** (Kong #574, web #589, recarga #591): **limpio**. `git merge-tree`
  → `c213658e3` sin conflictos. `app.dart` se mezcla solo: el PR agrega una línea en
  `_hidratarSesion`.
- CI de `60e2d7165`: 16 en verde (Frontend, App — goldens (Linux), App — navegación en simulador iOS,
  Dependencias/secretos y los cinco corredores, entre otros). Release iOS (macOS) en `failure`,
  que la orquestadora atribuye a BR-22. No lo verifiqué.

## Estado

| ID | Estado | Evidencia |
|---|---|---|
| R-B-09 | Cerrado | `_sesion` se guarda en `initState`. La prueba temporal de desmontaje no lanza (`REVB excepcion al desmontar: null`). `verificar_identidad_desmontaje_test` (con sesión: no lanza, vacía el alta y **borra la foto del disco**; con la sesión caída: no lanza y conserva los datos) en verde. `p3-dirigidos.txt`. |
| R-B-10 | **A medias → R-B-14** | Registro de rutas en el almacén seguro: guarda **solo rutas** del directorio temporal de la app (`["…/T/…/anverso.jpg"]`), sin contenido, sin nombre ni número de documento, y nada se loguea. El arranque borra todo (`app.dart`, `_hidratarSesion`). El borrado **en el cierre** no es inmediato: ver R-B-14. |
| R-B-11 | Cerrado (ver R-B-15) | Barrido: 401, 403 y 422 `AP-CU04-08` → sesión cerrada. 429, 500, 502, 503 y 504 → sigue activa y la pantalla recibe un error de red. `refresco_sin_respuesta_test` y `cliente_refresco_test` (ahora con 401) en verde. |
| R-B-12 | Cerrado | Lista blanca `local`/`test`, sin distinguir mayúsculas, y todos los perfiles activos tienen que estar en ella (`soloPerfilesDePrueba`). `SolicitarVerificacionCorreoTest` 2/2: con el aleatorio llama a `enviarCodigo`, con el fijo `never()`. `CodigoDeCorreoPorPerfilTest` 6/6 sobre el árbol con `dev` mergeado (`p3-backend.txt`). |

## Hallazgos nuevos

### R-B-14 — Media — En el cierre de sesión las fotos se borran «a la próxima lectura», no al cerrar

- El borrado en el cierre vive en `inicioDelAlta` (`resguardo_de_verificacion.dart`, dentro de
  `AltaNotifier.build`): `if (!sesion.activa) unawaited(fotos.borrarTodas())`. `altaProvider` mira
  la generación de sesión, pero Riverpod lo reconstruye **solo si alguien lo lee o lo escucha**. Ni
  `Sesion.cerrar`/`_borrarTokens` ni `CierreDeSesion` llaman a `FotosDeIdentidad.borrarTodas()`. La
  prueba del ejecutor fuerza la lectura después de cerrar (`fotos_de_identidad_test.dart:67`,
  «la generación nueva reconstruye el alta»), y por eso no lo ve.
- **Reproducción** (prueba temporal `evidencia-rev/p3-prueba-temporal.dart.txt`, salida en
  `p3-dirigidos.txt`):
  ```text
  REVB tras cerrar sin leer el alta: existe=true
  REVB tras volver a entrar y leer el alta: existe=true
  ```
  Si la misma persona vuelve a entrar y abre la verificación, `build` corre con la sesión **activa**
  y tampoco borra. El resguardo ya quitó las capturas del estado, así que la foto queda huérfana
  hasta el próximo arranque de la app.
- **Corregir.** Borrar desde el cierre mismo: un oyente de `Sesion` que llame a
  `fotosDeIdentidadProvider.borrarTodas()` al pasar a anónima (como `_alCambiarSesion` en
  `app.dart`, que ya olvida el candado), o desde `CierreDeSesion.ejecutar`/`Sesion._cerrar`. Agregar
  una prueba **sin** leer `altaProvider` después del cierre.

### R-B-15 — Baja — `AP-CU04-08` en el refresco no es «sesión inválida»

- Según el contrato (`servicios/identidad/src/main/resources/openapi/identidad.yaml`, `/sesion/refrescar`),
  `AP-CU04-08` es un 422 **POLITICA_FALTANTE**: falta configuración en el servidor
  (`RenovarSesion.java:214`). Un refresh vencido, revocado o reusado responde 401 `AP-SES-01`.
  Cerrar por `AP-CU04-08` desloguea a todos por un error de configuración. Lo pidió la orquestadora,
  así que lo dejo como decisión a confirmar, no como defecto.
- Un 400 (no está en el contrato) se trata como transitorio: la sesión no se cierra nunca por esa vía
  hasta el tope de 8 h. Es aceptable, pero queda dicho.

### R-B-16 — Baja — Un borrado fallido se olvida

- `eliminarRutaLocal` se traga la `FileSystemException` y después `borrarTodas` borra el registro
  completo (`fotos_de_identidad.dart`, `borrarTodas`): una foto que no se pudo borrar ya no se
  reintenta en el próximo arranque. Además, si falla la escritura del registro (`anotar`), el error se
  traga en `_encolar` sin rastro. Conviene volver a anotar las rutas que siguen existiendo después
  del borrado.

### R-B-17 — Baja — Release iOS en rojo en la cabeza

- `Release iOS (macOS)` está en `failure` en `60e2d7165`. La orquestadora lo atribuye a BR-22
  (intermitente y anterior). Mergear solo con esa atribución confirmada.

## Regresión con `dev` mergeado (local, sin push)

```text
$ git merge origin/dev (f590d2e29) && flutter test test/identidad test/widget test/unidad test/navegacion --timeout 60s
01:00 +977 -15: Some tests failed.
```

15 rojos = **14 goldens de Linux comparados en la Mac** (el mismo conjunto de las pasadas 1 y 2) + **1
prueba temporal de la revisora** (R-B-14). Sin regresiones fuera de eso: sesión real, candado
(`capa_de_bloqueo_*`), MFA (`pantalla_mfa`), tope de 8 h (`tope_de_sesion`), `guardian_de_sesion`,
`purga_de_sesion`, `cierre_de_sesion`, la web de escritorio (`escritorio_*`, `shell_por_ancho`) y la
recarga en verde. `p3-regresion-merge-dev.txt`.

## No cubierto (pasada 3)

- Nada en teléfono ni en simulador, ni contra TEST. No demostré en la app real con qué frecuencia
  queda `altaProvider` sin oyentes al cerrar la sesión: R-B-14 está probado en el contenedor de
  Riverpod.
- Para compilar con `dev` mergeado copié los clientes Dart generados del worktree de
  `claude/corr-a-recarga-cuenta` (#591, ya en `dev`). Una regeneración local con Gradle dejó los
  clientes inconsistentes y la descarté.

## Qué corregir para pasar

1. R-B-14: borrar las fotos desde el propio cierre de sesión y probarlo sin leer el alta.
2. Bajas (pueden quedar como deuda declarada): confirmar con Pablo y la orquestadora si
   `AP-CU04-08` cierra la sesión (R-B-15), reintentar los borrados fallidos (R-B-16) y confirmar
   BR-22 (R-B-17).

---

# Pasada 4 — cabeza `ce8de62fe`

> **VEREDICTO PASADA 4: PASS — 0 Bloqueantes · 0 Altas · 0 Medias.** Quedan las Bajas declaradas
> (R-B-17: jobs de iOS).

- Fecha: 2026-12-04. Revisado `60e2d7165..ce8de62fe` (1 commit: `refrescador.dart` y
  `fotos_de_identidad.dart`, más pruebas). Probado sobre el árbol mergeado localmente con `origin/dev`,
  sin conflictos.

| ID | Estado | Evidencia (`evidencia-rev/p4-dirigidos-y-regresion.txt`) |
|---|---|---|
| R-B-14 | Cerrado | `fotosDeIdentidadProvider` escucha la `Sesion` y borra al pasar de activa a sin sesión. Con la prueba temporal (sin volver a leer el alta después del cierre): `cierre voluntario`, `caducada` y `cerrada` → `existe=false registro=null`. El provider lo crea `app.dart` al arrancar y no es autoDispose, así que siempre está escuchando. |
| R-B-15 | Cerrado | `esRechazoDelRefresco` cierra solo con 401 o 403. `refresco 422 AP-CU04-08 -> activa=true`. |
| R-B-16 | Cerrado | Una ruta cuyo borrado falla queda anotada y se reintenta: `intentos=2`, registro presente después del primer intento fallido y `null` después del segundo. `_borrarYConfirmar` verifica en disco que el archivo ya no exista. |
| R-B-17 | Baja abierta | CI de `ce8de62fe`: 16 en verde (Frontend, App — goldens (Linux), gitleaks, cinco corredores). «App — navegación en simulador iOS» y «Release iOS» seguían **sin conclusión** al revisar. Mergear con la navegación iOS en verde y BR-22 confirmado. |

**Regresión** (`test/identidad test/unidad test/navegacion test/widget`, con `dev` mergeado):
`+973 -14`. Los 14 rojos son exactamente los goldens de Linux comparados en la Mac de las pasadas
anteriores. Sesión real, candado, MFA, tope de 8 h, `cliente_refresco`, `refresco_sin_respuesta`,
`verificacion_retomada`, `verificar_identidad_desmontaje` y `fotos_de_identidad`: en verde.

**No cubierto:** nada en teléfono ni en simulador, ni contra TEST.
