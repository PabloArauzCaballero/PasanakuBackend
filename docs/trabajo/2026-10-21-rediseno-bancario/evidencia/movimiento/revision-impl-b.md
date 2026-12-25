# H5.S3.M2 — Revisión final de movimiento (`review-animations` + `improve-animations`) — 2026-12-09

Alcance: lo que animó el rediseño en `apps/movil/lib` y `packages/diseno_flutter/lib`.
Método: búsqueda estática de widgets animados + lectura de cada uno + los 20 MP4 de `videos-h5.md`
(cuadros extraídos y mirados) + la prueba de diez segundos (`diez-segundos.md`).

## Qué se revisó
- 44 archivos usan `AnimationController`, `Animated*` o `TweenAnimationBuilder`.
- 22 no nombran `reducirMovimiento` / `duracionPara` / `disableAnimations`: se leyeron uno por uno.
  - 21 toman su duración de `duracion(context, Movimiento.x)`, que devuelve `Duration.zero` con reducir
    movimiento, o la reciben ya resuelta de quien los usa (`barra_pestanas_destino`, `carrusel`, `hoja_de_seleccion`).
  - La capa de bloqueo se resincroniza con reducir movimiento (H5.S3.M4) y el destello de la prueba de vida
    pasa por `duracion` (`pantalla_prueba_de_vida.dart:69`).
- Duraciones de `Movimiento` por encima de 320 ms (`movimiento.dart`): `celebracionDeAlta` 360, `reintento` 400,
  `destelloDeCaptura` 500, `confetiDeAporte` 900 (tope declarado), y los bucles ambientales `brillo` 1100 y
  `brilloDeEsqueleto` 1800 (esqueleto, permitido). Las cuatro primeras **no se tocaron**: el CA pide ≤ 320 ms
  «si la dispara la persona» y estas responden a un resultado (alta, reintento, captura, aporte confirmado
  por el servidor), no a un toque. Queda como decisión a confirmar con Pablo (ver abajo).

## Hallazgos y qué se hizo
| # | Hallazgo | Severidad | Corrección |
|---|---|---|---|
| 1 | `tour_en_stages_pie.dart:37`: puntos del tour con `Duration(milliseconds: 250)` literal; no respetaban reducir movimiento (95.5.1) ni usaban el token (95.1.5) | Alta | Usa `duracion(context, Movimiento.cambioDeEstado)`. Prueba `tour_en_stages_movimiento_test.dart` (3 niveles); con el literal vuelto a poner falla en 2 de 3 («Expected: {0:00:00} Actual: {0:00:00.250}») |
| 2 | `CelebracionDeExito`: el tilde era verde sobre verde (invisible) | Alta | `sobreVerdeSolido`, con prueba y mutante (ver `videos-h5.md`) |
| 3 | Los puntos del tour animan `width` (propiedad de layout) | Baja | Sin cambio: 6 elementos, ~150 ms. La pieza «indicador con resorte» sigue pendiente (H6.S3.M2) y la reemplazará por transform |

## No cubierto
Dispositivo real; perfil de cuadros (H5.S3.M1 sigue A MEDIAS); no se revisó el backoffice web. La revisión
es sobre el código y los videos, no sustituye mirarlo en un teléfono.

## Decisiones y ambigüedades
- ¿`celebracionDeAlta` (360 ms), `reintento` (400 ms) y `destelloDeCaptura` (500 ms) cuentan como «disparadas por la persona»? Supuesto: no, porque las dispara un resultado. Confirmar con Pablo; si cuentan, hay que bajarlas a ≤ 320 ms.
