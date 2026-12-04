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
