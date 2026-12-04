# Diagnóstico — la web del participante en escritorio (H1.S1.M1)

Fecha: 2026-12-04 · Base: `origin/dev` @ `c18e6901f`.

## Qué es «la web»

- `despliegue/TEST.md:9`: `https://app.aportaya.161.97.85.216.sslip.io` — «la app móvil, en el navegador».
  Es `apps/movil` compilada con Flutter web (build `movil-web`); no es el sitio `apps/web`.

## Por qué se ve como «una copia barata de lo mobile»

1. **La web entera va dentro de un teléfono dibujado.** `packages/diseno_flutter/lib/moviles/como_en_un_telefono.dart`
   (envuelve toda la app en `apps/movil/lib/app_real.dart:46`): en web y desde 600 px, la app se maqueta a
   **430 × 932** y se escala (hasta ×1,8) dentro de un marco con borde y sombra, centrado sobre `surface2`.
   El `MediaQuery` se reescribe a 430: ninguna pantalla puede enterarse de que hay más lugar.
   Su comentario lo dice: «Esto es la app móvil corriendo en el navegador, no una versión de escritorio».
2. **No existe ningún corte de escritorio.** Búsqueda en `apps/movil/lib` de `LayoutBuilder`,
   `MediaQuery.sizeOf`, `maxWidth`, `kIsWeb`: solo aparecen ajustes locales de componentes
   (`campos_de_nombre.dart:97`, `campos_del_carnet.dart:18` < 480, `pantalla_pautas_de_fotos.dart:95` < 400,
   `cobro_de_recarga.dart:75` dos columnas del QR, topes de 320/360/420/480 en portada, bienvenida,
   escanear y candado). Ningún `NavigationRail`, ningún menú lateral, ningún breakpoint ≥ 600 en la app.
3. **La navegación es solo la barra inferior del celular.** `apps/movil/lib/navegacion/shell.dart`:
   `Scaffold(bottomNavigationBar: BarraPestanas(…))` con Inicio · Grupos · [QR] · Movimientos · Perfil,
   sin variante por ancho.
4. **Las pantallas son una columna de teléfono.** Inicio (`billetera/cuerpo_de_saldo.dart`), grupos
   (`pasanaku/pantalla_mis_grupos.dart`), un grupo (`pasanaku/seccion_del_grupo.dart`), movimientos
   (`billetera/lista_de_movimientos.dart`) y extracto (`billetera/lista_del_extracto.dart`) son `ListView`
   o `Column` de ancho completo con relleno `Espacio.s4`; los movimientos son filas apiladas pensadas para
   el pulgar.

## Lo que se ve hoy a 1280 px

Capturas generadas con `flutter test test/capturas/escritorio --update-goldens --dart-define=FASE=antes`
(test de widget que envuelve la app real con `ComoEnUnTelefono(esWeb: true)`, igual que la web), en
`evidencia/capturas/antes/` (no versionadas). Lo observado en cada una se anota en la sección siguiente.

## Observaciones de las capturas «antes»

(ver abajo, completadas tras mirarlas con la herramienta de lectura de imágenes)
