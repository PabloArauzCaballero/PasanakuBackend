# Reporte — Logo Aporteo (diseño propio) en la app, el ícono del launcher y el ingreso del backoffice

> **AVANCE: 8 / 9 — 88,9 %.** Falta H1.S4.M1 (excepción del guard `sin_capturas.sh`): decisión de Pablo. Sin ella, el
> job de CI que corre ese guard va a marcar en rojo los 10 PNG de marca nuevos.

- Fecha: 2026-12-11 · Plan: [PLAN.md](./PLAN.md) · Rama: `richard-p/logo-aporteo` (desde `origin/dev` `6ea246d1`)
- Responsable: **Richard-P**
- Peldaño de evidencia: app móvil y backoffice `VERIFIED_FUNCTIONAL_ONLY`-visual en arnés (goldens y navegador real
  con capturas inspeccionadas); **no** se instaló un APK/IPA en un teléfono (ver No cubierto). Trabajo: `TESTED`.

## Completado
| ID | Qué se logró | Comando | Resultado |
|---|---|---|---|
| H1.S1.M1 | Maestros del usuario + generador que quita el verde `#005A39` y produce el logo/isotipo sin fondo 1x/2x/3x | `python3 herramientas/marca-aporteo/generar.py` | PASS — `evidencia/generar.txt`; esquinas alfa 0 |
| H1.S1.M2 | Ícono del launcher: Android legacy (5 densidades) + adaptativo `mipmap-anydpi-v26` (fondo verde, arcos en zona segura), iOS sin alfa, web de Flutter | mismo comando | PASS — tamaños en `evidencia/generar.txt`; simulación círculo/squircle inspeccionada |
| H1.S2.M1 | `LogoAporteo` / `IsotipoAporteo` en `packages/diseno_flutter/lib/atomos/logo_aporteo.dart` | `flutter analyze …` | PASS — `evidencia/analyze.txt` (No issues found) |
| H1.S2.M2 | La portada muestra el logo con título (200 px; 144 px en pantallas < 800 px de alto) | capturas 360/600/1024 × claro/oscuro | PASS — inspeccionadas |
| H1.S2.M3 | Iniciar sesión muestra el isotipo nuevo | capturas | PASS — inspeccionadas |
| H1.S2.M4 | Regresión de la app | `flutter test test/goldens` ×2 · `yarn test:front` · `yarn test:a11y` | PASS — 492/492 dos corridas, 1618/1618, 32/32 |
| H1.S3.M1 | Backoffice: el panel verde del ingreso muestra el logo con título | `yarn typecheck` · `ng lint` · `ng test` ingreso+acceso | PASS — exit 0, «All files pass linting», 13/13 |
| H1.S3.M2 | Backoffice < 1024 px: isotipo con su verde sobre la tarjeta (ingreso y pantallas de acceso) | capturas 390/820 × claro/oscuro | PASS — inspeccionadas |

## A medias
ninguna

## Pendiente
| ID | Estado | Qué lo destraba |
|---|---|---|
| H1.S4.M1 | BLOQUEADO — `DECISION_REQUIRED` | `scripts/ci/sin_capturas.sh` rechaza toda imagen nueva fuera de su allowlist. Los 10 PNG nuevos de `packages/diseno_flutter/assets/marca/**`, `apps/backoffice/public/marca/*` y `herramientas/marca-aporteo/maestros/*` son recursos del producto, no capturas. Las excepciones existentes (íconos 3D) las decidió Pablo; la edición del guard se denegó en esta sesión. Destraba: Pablo aprueba una excepción acotada a esas tres carpetas o indica otra ubicación. |

## Evidencia
```text
$ flutter analyze lib/pantallas/identidad/banda_de_marca.dart lib/pantallas/identidad/banda_de_ingreso.dart ../../packages/diseno_flutter/lib/atomos/logo_aporteo.dart
No issues found! (ran in 6.0s)

$ flutter test test/goldens   (antes del cambio, en dev, los 7 archivos afectados)
00:10 +37: All tests passed!
$ flutter test test/goldens   (con el cambio, antes de regenerar)
30 fallos: 29 diferencias de píxeles + 1 de layout (h8_portada_mfa_oscuro_test: garantías 600 > botones 560)
$ flutter test test/goldens   (después de ajustar el logo, precargar la imagen y regenerar) — corrida 1 y 2
01:27 +492: All tests passed!
01:31 +492: All tests passed!

$ yarn test:front (apps/movil)          05:04 +1618: All tests passed!
$ yarn test:a11y  (apps/movil)          00:08 +32: All tests passed!
$ diseno_flutter: unidad+widget 457 · goldens 56 · a11y 16 — All tests passed!

$ apps/backoffice: yarn typecheck → exit 0 · ng lint → All files pass linting. · verificar_frontend.py → TODO OK
$ ng test (ingreso + acceso) → Test Files 3 passed (3) · Tests 13 passed (13)
$ Playwright contra ng serve :4300, /ingreso, 390/820/1366 × claro/oscuro, movimiento reducido
1366-light logo cargado=true · 1366-dark logo cargado=true
Consola/red: solo 502 en /api/v1/sesion/refrescar (no había backend levantado; ajeno al logo).
```
- Archivos en `evidencia/`: `generar.txt`, `analyze.txt`, `goldens-movil-corrida1.txt`, `goldens-movil-corrida2.txt`,
  `app-test-front.txt`, `app-test-a11y.txt`, `app-identidad-widget.txt`, `backoffice-typecheck.txt`,
  `backoffice-lint.txt`, `backoffice-spec.txt`.
- Artifact de capturas: no versionadas (regla 95.7.1). Se entregaron en la conversación de la sesión
  (ícono simulado, portada/ingreso de la app 360 claro/oscuro, backoffice 1366 claro/oscuro y 390/820). Si se abre PR,
  adjuntarlas ahí.
- Goldens regenerados (versionados, regla 95.7.1): 31 en `docs/trabajo/2026-10-11-alta-atlas-sesion-premium/evidencia/`
  y `apps/movil/test/goldens/{goldens,imagenes}/`, más 2 en `docs/trabajo/2026-12-01-ejec3-movil-ciclo/…` y
  `…/h1-ingreso-caducada.png`. Todos muestran el logo nuevo (inspeccionados).

## No cubierto
- **Instalación real**: no se construyó APK ni IPA (no hay SDK de Android ni Xcode en el contenedor). El ícono del
  launcher se verificó por tamaños y simulación de máscara, no en un teléfono. Verificar con el workflow
  `apk-de-prueba.yml` o un build local.
- Splash nativo (`launch_background.xml`, `LaunchImage`) no se tocó.
- `packages/diseno_flutter/test/capturas/*` (60 fallos) no está en ningún script de CI; no se comparó contra `dev`.
- El símbolo dibujado (`Marca`/`PintorDeMarca`) sigue en el menú lateral, el refresco, la apertura, la capa de
  bloqueo; y `SimboloDeMarca` sigue en la barra del backoffice ya logueado. Fuera de alcance.
- Landing pública y apps Angular `web` y `portal-socios`: sin cambios.

## Desvíos del plan
- Agregado a pedido del usuario a mitad de sesión: H1.S3 (ingreso del backoffice). H1.S3.M2 se agregó al ver que, bajo
  1024 px, el panel se oculta y quedaba el símbolo viejo.
- El logo de la portada no es siempre 200 px: 144 px en pantallas bajas, porque el test de layout existente lo exigía.
- Se tocó el arnés de tests (`apps/movil/test/comun.dart`, `transiciones_golden_test.dart`, `h10_ingreso_visual_test.dart`)
  para precargar las imágenes de marca: sin eso los goldens eran no deterministas.
- H1.S4 no estaba previsto: lo destapó la revisión del guard antes de commitear.

## Riesgos residuales
- CI rojo en el guard `sin_capturas` hasta que se decida H1.S4.M1.
- Los goldens los regeneré en Linux con Flutter 3.44.8 (la versión del CI). Si el job de goldens de macOS compara otros
  archivos, puede requerir regenerar ahí.
- El lema del logo a 144 px es chico (texto decorativo dentro de la imagen; el nombre accesible lo lee completo).

## Decisiones y ambigüedades
- «La página»: se interpretó como el ingreso del backoffice (la imagen que mandó el usuario) y la app. La landing y la
  web pública no se tocaron — confirmar con Richard-P si también van.
- Nombre «Aporteo» vs «AportaYa»: el logo dice Aporteo; los textos de la app y del backoffice siguen diciendo AportaYa
  (salvo el `alt` del logo). Renombrar el producto es decisión de negocio — confirmar con Pablo.
- En el backoffice se quitó la palabra «AportaYa» del panel porque el logo ya dice APORTEO; se conserva «Backoffice».
