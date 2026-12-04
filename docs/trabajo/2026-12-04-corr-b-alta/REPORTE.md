> **AVANCE: 12 / 13 — 92,3 %.** Una microtarea BLOQUEADA (ENVIRONMENT): los goldens de Linux no se regeneraron porque Docker de la Mac no responde. El check de goldens del PR va a dar rojo hasta regenerarlos.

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

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H7.S1.M2 — goldens de Linux | BLOQUEADO (ENVIRONMENT) | Docker sano (`docker info` da 500 y después se cuelga). Comando: `docker run --rm -v "$PWD":/repo -w /repo/apps/movil pasanaku-flutter-linux:3.44.8 flutter test --update-goldens test/widget/silueta_de_cara_test.dart test/goldens/h10_alta_{contrato,actividad,correo,cuenta,documento,datos}_visual_test.dart test/goldens/h10_camara_visual_test.dart test/goldens/h10_prueba_vida_visual_test.dart test/goldens/h8_alta_oscura_test.dart test/goldens/h8_camara_identidad_permiso_oscuro_test.dart test/goldens/h8_break_ui_test.dart test/goldens/h8_prueba_vida_oscura_test.dart`. No hay contrato que simular (regla 65): es regenerar imágenes. |
| Prueba en el teléfono | TODO | Pablo, con TestFlight 4 |
| `CODIGO_CORREO_FIJO` en Coolify | TODO | operador (`despliegue/TEST.md`) |

## Evidencia
En `evidencia/`: H4 `h4-causa.md`, `h4-01-rojo.txt` (EXIT 1), `h4-02-verde.txt` (`+18`) · H5/H6 `h5-causa.md`, `h5-h6-dirigidos.txt` (4 fallas de los tests nuevos, corregidas), `h5-h6-dirigidos-2.txt` (`+24`) · análisis `analisis-1..4.txt`, `formato.txt`, `lint-movil.txt` · visual `capturas-1/2.txt`, `h6-revision-ui.md` · goldens `goldens-tocados-mac.txt` · regresión `regresion-identidad-widget-unidad.txt` · backend `h8-identidad-codigo-fijo.txt`, `h8-identidad-barrido.txt`.

Los 15 rojos de la regresión son todos `LocalFileComparator`: 6 de la silueta (cambio buscado, a regenerar en Linux) y 9 de ENVIRONMENT (referencias de Linux comparadas en la Mac, sobre pantallas que no se tocaron). No se comprobó corriendo `origin/dev` en la Mac.

## No cubierto
Teléfono real (llavero, cámara, preset y foco). El servidor de H4 es un doble en tres niveles (regla 65); TEST solo se consultó con `curl` para el 401. Los goldens en Linux. La integración de P2 contra Postgres: se usaron fuentes jOOQ copiadas de otro worktree. `yarn lint` de la raíz: solo el de movil. Los pasos 2–4 del alta no tuvieron rediseño propio: solo heredan el contenedor.

## Desvíos del plan
P2 entró a mitad del trabajo como H8.S1.M1. H4 no descarta el token sobrante, porque borrarlo cerraría sesiones legítimas; el plan quedó corregido. `paso_contrasena_test` cambió «se pide una vez» por «se pide dos veces», por el cambio de requisito de Pablo. Se tocó `pantalla_registro.dart` por la revisión de UI. `flock` no existe en macOS: se usó un equivalente sobre los mismos archivos de candado.

## Riesgos residuales
El recorte 16:9 del preset. El token sobrante queda guardado y sin usar. Si alguien corre identidad en producción con el perfil `local`, el código fijo se activa. El check de goldens queda rojo hasta regenerarlos. Los diffs de `clientes/dart` no se commitearon.

## Decisiones y ambigüedades
AMB-B1: el texto exacto del aviso no está capturado → Pablo. AMB-B2: repetir la contraseña revierte la decisión del 2026-10-30, por pedido textual de Pablo. AMB-B3: «muchísimo mejor» sin maqueta → Pablo. P2: se eligió «sin efecto en producción» en vez de impedir el arranque → orquestadora. P2: con el código fijo, el correo se sigue enviando → orquestadora.

Nada quedó corriendo.
