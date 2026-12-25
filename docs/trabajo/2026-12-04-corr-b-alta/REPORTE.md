> **AVANCE: 31 / 31 — 100,0 %.** H9.S1.M5 (ciclo real de tokens contra TEST) y H11.S1.M4 (rojo de «Release iOS» clasificado ENVIRONMENT) cerradas el 2026-12-07 (y H6.S1.M2, ya HECHO, mal leída como TODO por la palabra «TODO» de su celda: se reescribió la celda): `evidencia/h9-rb01-ciclo-real-test.txt`, `evidencia/h11-s1-m4-clasificacion.txt`.

## Ronda 4 — pasada 3 de REV-B (2026-12-04)

| Hallazgo | Qué se hizo | Evidencia |
|---|---|---|
| R-B-14 (Media) | Las fotos se borran **en el mismo cierre de sesión**. `fotosDeIdentidadProvider` escucha la `Sesion`: cuando pasa de activa a sin sesión, llama a `borrarTodas()`. Pasa con cualquier motivo, porque todos los cierres pasan por `Sesion.cerrar`. El arranque de la app crea el provider (`app.dart`), así que siempre está escuchando. El test cierra la sesión y mira el disco **sin volver a leer el alta**. | `fotos_de_identidad_test` (voluntario, tope de 8 h, revocación) · `h11-dirigidos.txt` (+23) |
| R-B-15 (Baja) | Un 422 `AP-CU04-08` (política faltante en el servidor, según el contrato) ya no cierra la sesión: se trata como transitorio. Solo cierran un 401 o un 403. | `refresco_sin_respuesta_test` |
| R-B-16 (Baja) | Después de borrar, se confirma que el archivo ya no existe. Si sigue ahí, la ruta queda en el registro y se reintenta en el próximo cierre o arranque. | `fotos_de_identidad_test` («una foto que no se pudo borrar queda anotada…») |
| Regresión (Mac) | `identidad`, `widget`, `unidad`, `navegacion`, `pasanaku`, `contrato` y `billetera`: pasan 1175 y fallan 14. Las 14 son las comparaciones golden de Linux corridas en la Mac, las de siempre. | `h11-regresion.txt` |
| CI de la ronda 3 | Sin rojos propios. «Release iOS (macOS)» falla también en `dev` (run 47259803579): es el e2e de deep link con patrol, que este cambio no toca. | run 47266668491 |

**Huecos de la ronda 4:** si falla la escritura del registro de rutas, no queda rastro (se traga en la cola). No tengo prueba en rojo propia de R-B-14: el rojo es el de REV-B (`p3-dirigidos.txt`, `existe=true`).

---

> AVANCE ronda 3: 26 / 27 — 96,3 %. Una microtarea en BLOQUEADO: el ciclo completo de tokens contra TEST (H9.S1.M5), por falta de una cuenta de TEST con clave y segundo factor. La pasada 2 de REV-B (FAIL) está corregida: R-B-09, R-B-10, R-B-11 y R-B-12.

## Ronda 3 — pasada 2 de REV-B (2026-12-04)

| Hallazgo | Qué se hizo | Evidencia |
|---|---|---|
| R-B-09 (Alta) | `PantallaVerificarIdentidad` guarda la `Sesion` en `initState`, así `dispose` ya no usa `ref`. Un test monta y desmonta la pantalla: no lanza, `abandonar()` corre y la foto se borra. Con la sesión caída tampoco lanza, y los datos quedan para retomar. | `verificar_identidad_desmontaje_test` en `h10-dirigidos-2.txt` (+21). El rojo es el de REV-B (`p2-r09-dispose-head.txt`): no lo re-corrí. |
| R-B-10 (Media) | `FotosDeIdentidad` anota en el almacén seguro las rutas de cada foto del alta (las rutas, nunca el contenido). Las borra en **todo** cierre de sesión: el voluntario, el tope de 8 h y la revocación, porque el alta se reconstruye sin sesión y llama a `borrarTodas()`. También borra al arrancar (`app.dart`) las fotos sueltas de una ejecución anterior. El resguardo para retomar ya no guarda fotos: al retomar, se conservan los datos y las fotos se sacan de nuevo. | `fotos_de_identidad_test`: los tres cierres; el arranque después de matar la app; registro corrupto |
| R-B-11 (Alta) | Solo cierran la sesión un 401, un 403 o el código `AP-CU04-08` del refresco (`esRechazoDelRefresco`). Un 429 o un 500/502/503/504 son transitorios: la sesión sigue y la pantalla recibe un error de red. Hay un test por código. `cliente_refresco_test` probaba que un **500** cerraba la sesión; lo pasé a 401, porque el requisito cambió. | `refresco_sin_respuesta_test` (8 casos nuevos) · `h10-cliente-refresco.txt` (+411) |
| R-B-12 (Baja) | El código fijo usa una **lista blanca** de perfiles: todos los activos tienen que ser `local` o `test`, sin distinguir mayúsculas. `PRODUCTION,local`, `Production,local`, `produccion,local`, `Prod,test` y `local,cualquiera` dan el código aleatorio. `SolicitarVerificacionCorreoTest`: con el código aleatorio se llama a `enviarCodigo`; con el fijo, nunca. | `h10-identidad.txt` (6/6 y 2/2), `h10-identidad-barrido.txt` |
| Regresión (Mac) | +1146 −15. Las 14 rojas que quedan son las comparaciones golden de Linux de siempre; la decimoquinta era `cliente_refresco_test` y ya pasa (ver R-B-11). `test/contrato` y `test/billetera`: +28. | `h10-regresion.txt`, `h10-regresion-2.txt` |

**Riesgos y huecos de la ronda 3:**
- `app.dart` es del shell. Le agregué una sola línea en el arranque (`fotosDeIdentidadProvider.borrarTodas()`); si choca con CORR-D, la línea va igual.
- Con un 5xx en el refresco la pantalla dice «error de red», no «servicio no disponible».
- Sin teléfono: no está probado contra un llavero ni un directorio temporal reales de iOS.
- La regla que borra las fotos en todo cierre también alcanza a las que esperan la subida después del alta (`seguimiento`) si la sesión se cierra en medio de esa subida: hay que repetirlas.

---

> AVANCE ronda 2: 21 / 22 — 95,5 %. Una microtarea en BLOQUEADO: no se pudo recorrer el ciclo completo de tokens contra TEST (H9.S1.M5), porque no hay ninguna cuenta de TEST con clave y segundo factor al alcance. Después de REV-B (FAIL) se corrigieron R-B-01 a R-B-07; los goldens de Linux ya están regenerados y en verde.

## Ronda 2 — correcciones de REV-B (2026-12-04)

| Hallazgo | Qué se hizo | Evidencia |
|---|---|---|
| R-B-01 (Alta) | Causa con sesión **activa**. Antes, un refresco **sin respuesta** (red cortada, app suspendida, o el `Dio` del refresco sin plazo) cerraba la sesión con `cerrada`, que es el aviso «Tu sesión se cerró». Ahora `Refrescador.intentar()` distingue tres casos: renovado, rechazado y sin respuesta. Solo un **rechazo del servidor** cierra la sesión; sin respuesta, la pantalla recibe un error de red y puede reintentar. El refresco usa ahora los mismos plazos que la app. Si la sesión se cae igual en medio de la verificación desde adentro, **se retoma**: la misma persona vuelve a entrar y sigue donde estaba, con las fotos (`ResguardoDeVerificacion`); si entra otra persona, se descarta y se borran las fotos. Hipótesis (a) y (d) descartadas con ruta; (b) no muestra «se cerró»; (c) parcial. Detalle en `h9-rb01-causa.md`. | rojo `h9-rb01-rojo.txt` (`Expected: true Actual: <false>`); verde `h9-dirigidos.txt` (+38) y `h9-rb01-retomar.txt` (+6) |
| R-B-01, contra TEST | `POST /sesion/refrescar` con un refresco inválido y sin cuerpo: `401 AP-SES-01`. El ciclo completo (ingreso, rotación, reuso) queda **BLOQUEADO**: falta una cuenta con clave y segundo factor. | `h9-rb01-causa.md` |
| R-B-02 (Alta) | 25 goldens regenerados en `pasanaku-flutter-linux:3.44.8`, sobre una copia con `tokens.dart`, los clientes, `docs/` y `packages/simulado`. Los miré. Corrida **sin** `--update-goldens` de `test/goldens`, `test/widget` y `test/identidad` en Linux: **+783, 0 fallas**. | `h9-goldens-linux-update.txt`, `h9-goldens-linux-verificacion.txt` |
| R-B-03 (Media) | Un solo bean. El código fijo exige perfil `local` o `test` **y ningún** perfil `production`, `prod` o `staging`, en cualquier combinación. Al arrancar deja un WARN, sin el valor, tanto si el fijo queda activo como si se ignora. Se agregó un test de perfiles combinados. | `h9-rb03-identidad.txt` (6/6), `h9-rb03-barrido.txt` |
| R-B-04 (Media) | `h4-causa.md` usa `$TOKEN_INVALIDO` en lugar del token. El que estaba era **sintético**: un JWT armado a mano, con firma `invalida`, que nunca fue emitido por el servidor. No hay nada que rotar. Igual queda en el historial. | `git show` del commit `e2e43930e` |
| R-B-05 (Baja) | `CampoContrasena.queMuestraElOjo`: los ojos se anuncian como «Mostrar contraseña» y «Mostrar la contraseña repetida». | `repetir_contrasena_test`, `paso_contrasena_test` |
| R-B-06 (Baja) | El visor calcula la proporción según la orientación aplicada (`VisorDelSensor`, `proporcionSegun`). | `visor_sin_aumento_test` (apaisado 16:9) |
| R-B-07 (Baja) | Con código fijo **no se manda el correo** (`seEnviaPorCorreo()` falso). La solicitud pasa igual a `ENVIADO`, que es el estado que exige la confirmación. | `CodigoDeCorreoPorPerfilTest` |
| CI del #590 (`8e7ffdadd`) | Todo en verde: Frontend, App — goldens (Linux), Dependencias, secretos e imagen (gitleaks, con la huella del JWT sintético en `.gitleaksignore` y su justificación), Formato, Los cinco corredores y Trivy. Cuando se escribió esto, «navegación en simulador iOS» y «Release iOS» (macOS) seguían corriendo. | `gh pr checks 590` |
| Regresión (Mac) | `test/identidad`, `test/widget`, `test/unidad`, `test/navegacion` y `test/pasanaku`: +1131 −15. Las 15 son las mismas comparaciones golden de Linux corridas en la Mac; en Linux pasan. | `h9-regresion.txt` |

**Riesgos y huecos de la ronda 2:**
- `verificacion_retomada_test` se escribió **después** del cambio. No tiene corrida en rojo; el comportamiento previo (`build()` devolvía el alta vacía) está descrito en `h9-rb01-causa.md`.
- Las fotos que se guardan para retomar viven en memoria y en archivos temporales hasta que la misma persona vuelve a entrar, entra otra persona o se mata la app.
- Dos `dart format` de un solo archivo corrieron sin el candado; después se re-verificaron con el candado.
- `SolicitarVerificacionCorreo`, en la rama sin envío de correo, no tiene un test propio: está cubierto por `seEnviaPorCorreo()` y por la lectura del código.

---

### Ronda 1 (texto original)

> AVANCE ronda 1: 12 / 13. Goldens bloqueados por Docker, ya resuelto en la ronda 2.

# Reporte — CORR-B: el alta no se traba, cámara cómoda, contraseña repetida y código de correo fijo en TEST

- Fecha: 2026-12-04 · Plan: [PLAN.md](./PLAN.md) · Rama: `claude/corr-b-alta` (desde `origin/dev`) · PR: #590 → `dev` (sin mergear)
- Peldaño por área: `apps/movil` sesión y alta (H4, H6) **TESTED** · cámara (H5) **TESTED**, solo el layout · `servicios/identidad` (P2) **TESTED**. Nada llega a VERIFIED: sin teléfono ni TEST desplegado.
- Escrito por la orquestadora con el texto que devolvió la ejecutora: el entorno no deja que un subagente escriba REPORTE.md.

## Causas raíz

### H4 — «Tu sesión se cerró / venció» en el alta
- Con sesión anónima, `_TrazaYSesion.onRequest` (`dominio/cliente.dart`) igual mandaba el token guardado en el almacén.
- Las rutas públicas responden 401 a un bearer inválido. Medido contra TEST con `curl`: `contratos/vigentes` da 200 sin token y 401 con uno inválido; `POST /usuarios/verificaciones/correo` da 400 sin token y 401 con uno inválido.
- Después del 401 el refresco falla, `Sesion.cerrar()` no hace nada con sesión anónima y el token sigue ahí: cada reintento vuelve a dar 401.
- Cómo queda un token con sesión anónima: `Sesion.hidratar` pasa a anónima sin borrar si leer el llavero lanza (iOS `unlocked_this_device`), y el llavero sobrevive a desinstalar la app. Qué pasó en el teléfono de Pablo no está demostrado.
- Rojo: `evidencia/h4-01-rojo.txt` (`Actual: ['Bearer viejo']`). Detalle: `evidencia/h4-causa.md`.

### H5 — «Mucho zoom»
1. El visor se estiraba: `Stack(fit: expand)` vence al `AspectRatio` de `CameraPreview` (≈10 % más alto en un iPhone).
2. `veryHigh` es 16:9 en iOS (`hd1920x1080`) y Android (`ratio16To9`), y recorta ~25 % del ancho del sensor.
3. La guía pedía acercarse de más: óvalo ~49 % del ancho con un juez que acepta desde 28 %; carnet al 86 %.

Se corrigieron 1 y 3. La 2 queda como riesgo residual (no hay preset 4:3 útil; `max` choca con el stream del detector y con el tope de 8 MB). Detalle en `evidencia/h5-causa.md`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H4.S1.M1 | Reproducido: con sesión anónima y token sobrante, el pedido sale con `Bearer viejo` | `flutter test --reporter expanded test/identidad/alta_sin_credencial_sobrante_test.dart` | ROJO esperado · `h4-01-rojo.txt` |
| H4.S1.M2 | Sin sesión no se manda el token ni se refresca; con sesión activa no cambia nada | mismo + `cliente_refresco`, `purga_de_sesion`, `guardian_de_sesion`, `retomar_solo_correo` | `+18` · `h4-02-verde.txt` |
| H5.S1.M1 | Causa del zoom contra el plugin instalado | lectura del código en `~/.pub-cache` | `h5-causa.md` |
| H5.S1.M2 | El visor conserva la proporción, en tres niveles | `flutter test test/widget/visor_sin_aumento_test.dart` | `h5-h6-dirigidos-2.txt` (`+24`) |
| H5.S1.M3 | Óvalo ~39 %; carnet 74 % sobre la cámara y 86 % en el carrusel | mismo + regresión | `regresion-identidad-widget-unidad.txt` |
| H6.S1.M1 | Repetir la contraseña en el paso 1 y en la clave al final; no avanza; error en el campo y con foco; sin pedidos al servidor | `flutter test test/identidad/repetir_contrasena_test.dart test/identidad/paso_contrasena_test.dart` | `h5-h6-dirigidos-2.txt` |
| H6.S1.M2 | Pasada visual: ancho máximo de 560 dp, intro que se desplaza, tarjeta solo con los campos | `dart analyze --fatal-infos` · `verificar_frontend.py movil` | `No issues found!` · `TODO OK` |
| H6.S1.M3 | Matriz de 4 estados × 3 anchos × 2 temas, mirada | `flutter test test/capturas/corr_b_alta_capturas_test.dart --update-goldens` | `+24` · `capturas-2.txt` |
| H6.S1.M4 | Autorrevisión `ui-quality-review` | — | 15/16, sin bloqueantes · `h6-revision-ui.md` |
| H8.S1.M1 | Código de correo fijo solo con `local`/`test` + `CODIGO_CORREO_FIJO`; con `production`/`staging` es aleatorio; un valor inválido no arranca y no se muestra | `./gradlew :servicios:identidad:test -x generateJooq --tests '*CodigoDeCorreoPorPerfilTest'` + `testBarrido spotlessCheck` | 4/4 · `h8-identidad-*.txt` |
| H7.S1.M1 | Lint, análisis y regresión | `flutter test test/identidad test/widget test/unidad test/navegacion --timeout 60s` | `+901 −15` (los 15 son goldens) |
| H7.S1.M3 | PR | `gh pr create` | #590 |
| H9.S1.M5 | Ciclo real de tokens contra TEST: el refresco válido rota, el reuso fuera de la gracia y el inventado dan 401, y el reuso revoca la familia | guion en el VPS con SINT-E2E-A | PASS — `evidencia/h9-rb01-ciclo-real-test.txt` |
| H11.S1.M4 | Sin rojos propios en #590: el rojo de Release iOS es del simulador (ENVIRONMENT) y no se repite en 11 corridas | `gh api …/jobs/145098442658/logs` + 11 jobs verdes | PASS — `evidencia/h11-s1-m4-clasificacion.txt` |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.S1.M2 — goldens de Linux | BLOQUEADO (ENVIRONMENT) | Docker sano (`docker info` da 500 y después se cuelga). Comando: `docker run --rm -v "$PWD":/repo -w /repo/apps/movil pasanaku-flutter-linux:3.44.8 flutter test --update-goldens test/widget/silueta_de_cara_test.dart test/goldens/h10_alta_{contrato,actividad,correo,cuenta,documento,datos}_visual_test.dart test/goldens/h10_camara_visual_test.dart test/goldens/h10_prueba_vida_visual_test.dart test/goldens/h8_alta_oscura_test.dart test/goldens/h8_camara_identidad_permiso_oscuro_test.dart test/goldens/h8_break_ui_test.dart test/goldens/h8_prueba_vida_oscura_test.dart`. No hay contrato que simular (regla 65): es regenerar imágenes. |
| Prueba en el teléfono | TODO | Pablo, con TestFlight 4 |
| `CODIGO_CORREO_FIJO` en Coolify | TODO | operador (`despliegue/TEST.md`). Ya no hace falta para H9.S1.M5: se usó la cuenta sintética SINT-E2E-A |

## Evidencia
En `evidencia/`: H4 `h4-causa.md`, `h4-01-rojo.txt` (EXIT 1), `h4-02-verde.txt` (`+18`) · H5/H6 `h5-causa.md`, `h5-h6-dirigidos.txt` (4 fallas de los tests nuevos, corregidas), `h5-h6-dirigidos-2.txt` (`+24`) · análisis `analisis-1..4.txt`, `formato.txt`, `lint-movil.txt` · visual `capturas-1/2.txt`, `h6-revision-ui.md` · goldens `goldens-tocados-mac.txt` · regresión `regresion-identidad-widget-unidad.txt` · backend `h8-identidad-codigo-fijo.txt`, `h8-identidad-barrido.txt`.

Los 15 rojos de la regresión son todos `LocalFileComparator`: 6 de la silueta (cambio buscado, a regenerar en Linux) y 9 de ENVIRONMENT (referencias de Linux comparadas en la Mac, sobre pantallas que no se tocaron). No se comprobó corriendo `origin/dev` en la Mac.

## No cubierto
- H9.S1.M5: el JWT de acceso ya emitido sigue valiendo hasta su vencimiento después de revocar la familia (validación sin estado contra el JWKS, ADR-024). Observado, no clasificado como defecto.
Teléfono real (llavero, cámara, preset y foco). El servidor de H4 es un doble en tres niveles (regla 65); TEST solo se consultó con `curl` para el 401. Los goldens en Linux. La integración de P2 contra Postgres: se usaron fuentes jOOQ copiadas de otro worktree. `yarn lint` de la raíz: solo el de movil. Los pasos 2–4 del alta no tuvieron rediseño propio: solo heredan el contenedor.

## Desvíos del plan
P2 entró a mitad del trabajo como H8.S1.M1. H4 no descarta el token sobrante, porque borrarlo cerraría sesiones legítimas; el plan quedó corregido. `paso_contrasena_test` cambió «se pide una vez» por «se pide dos veces», por el cambio de requisito de Pablo. Se tocó `pantalla_registro.dart` por la revisión de UI. `flock` no existe en macOS: se usó un equivalente sobre los mismos archivos de candado.

## Riesgos residuales
- El timeout de «background assertion» del simulador de iOS puede volver a dar un rojo aislado en «Release iOS» sin relación con el cambio; se reconoce por la firma de `evidencia/h11-s1-m4-clasificacion.txt`.
El recorte 16:9 del preset. El token sobrante queda guardado y sin usar. Si alguien corre identidad en producción con el perfil `local`, el código fijo se activa. El check de goldens queda rojo hasta regenerarlos. Los diffs de `clientes/dart` no se commitearon.

## Decisiones y ambigüedades
AMB-B1: el texto exacto del aviso no está capturado → Pablo. AMB-B2: repetir la contraseña revierte la decisión del 2026-10-30, por pedido textual de Pablo. AMB-B3: «muchísimo mejor» sin maqueta → Pablo. P2: se eligió «sin efecto en producción» en vez de impedir el arranque → orquestadora. P2: con el código fijo, el correo se sigue enviando → orquestadora.

Nada quedó corriendo.
