# Revisión final de movimiento (H5.S3.M2) — 2026-12-08

Método: las diez normas de `review-animations` (justificado, frecuencia, easing, < 300 ms, origen, interrumpible,
solo transform/opacity, reducir movimiento, enter/exit asimétrico, cohesión) y la jerarquía de remedios de
`improve-animations` (borrar → reducir → easing → origen → interrumpible → GPU → asimetría), aplicadas al código
Flutter de `packages/diseno_flutter/lib` y `apps/movil/lib`. Es una **lectura de código más barridos con `git grep`**:
no se vio ninguna animación corriendo en un dispositivo (eso es H5.S2.M* con MP4, pendiente).

Barrido 1 — animaciones sin manejo de «reducir movimiento»: `git grep` de `AnimationController(`, `Animated*(`,
`TweenAnimationBuilder`, `.repeat(` en archivos que no mencionan `reducirMovimiento`/`duracion(`/`disableAnimations`:
3 archivos. `capa_de_bloqueo.dart` es falso positivo (lo maneja en `capa_de_bloqueo_animacion.dart:5`);
`barra_pestanas_destino.dart` recibe `duracionIcono` ya resuelta por quien la monta; `tour_en_stages_pie.dart` era real.

Barrido 2 — duraciones escritas a mano fuera de `Movimiento` (`git grep "Duration(milliseconds"`), clasificadas abajo.

## Hallazgos corregidos

| # | Dónde | Norma | Qué estaba mal | Remedio aplicado |
|---|---|---|---|---|
| C1 | `moviles/tour_en_stages_pie.dart` (puntos de página) | 8, 7, 4 | `AnimatedContainer` de 250 ms fijos que animaba el **ancho** e ignoraba «reducir movimiento» | `duracion(context, Movimiento.cambioDeEstado)` (150 ms; 0 con reducir). El ancho de un punto de 6 dp sigue siendo layout: se deja declarado, el costo es mínimo |
| C2 | `moviles/tour_en_stages.dart` (Siguiente/Atrás) | 8, 3, 4 | `nextPage` de 320 ms con `easeOutCubic` genérico, sin respetar «reducir movimiento» | `Movimiento.pagina` (300 ms) + `Movimiento.llega`; con reducir, `jumpToPage` (`animateToPage` con duración cero falla una aserción del framework: lo descubrió la prueba) |
| C3 | `moviles/tour_en_stages.dart` `mostrar` | 10 | Hoja con animación propia, distinta de las demás | Pasa por `mostrarHojaDeMarca` (H5.S2.M5) |
| C4 | `alianzas/mostrar_hoja.dart`, `HojaDeConfirmacion.mostrar`, `mostrarHojaDeSeleccion` | 10, 8 | Cada hoja con su animación por omisión | Unificadas en `mostrarHojaDeMarca` (H5.S2.M5) |

Pruebas: `packages/diseno_flutter/test/widget/tour_en_stages_movimiento_test.dart` (4: correcto, límite ×2, inválido).

## Hallazgos NO corregidos (declarados, con motivo)

| # | Dónde | Norma | Observación | Por qué no se tocó |
|---|---|---|---|---|
| N1 | `moviles/transicion_con_zoom.dart` 340/260 ms | 4 | Supera 300 ms | Sin uso en `apps/movil/lib` (0 archivos): código sin consumidor; borrarlo es decisión de quien lo mantiene |
| N2 | `moleculas/aparicion_escalonada.dart` 45/280 ms por omisión | 10 | El vocabulario de Inicio usa 30/220 | Lo pasa explícito `billetera/lista_de_movimientos.dart:68`; cambiar el valor por omisión mueve otras pantallas sin captura que lo respalde |
| N3 | `atomos/numero_que_sube.dart` 650 ms | 4 | Supera 300 ms | Es un conteo de celebración, no una respuesta al dedo; se respeta «reducir movimiento» (`numero_que_sube.dart:71`) |
| N4 | `moviles/apertura_de_marca.dart` 1400 ms | 4 | Supera 300 ms | Apertura de portada, ocasión rara; respeta reducir (`apertura_de_marca.dart:51`) |
| N5 | `organismos/celebracion_stage*.dart` 12 s / 2,5 s | 1, 2, 4 | Bucles largos | Sin uso en `apps/movil/lib`; respeta reducir (`celebracion_stage.dart:118`) |
| N6 | `moleculas/riel_de_turnos.dart` pulso 800 ms | 2 | Bucle | Es el «turno actual», la excepción permitida por la política (H5.S2.M9) |
| N7 | `moviles/tour_en_stages_datos.dart` | — (no es de movimiento) | Textos con cifras de puntos («+50 pts», «+500 pts») sin fuente en el repo | Fuera de alcance; además `TourEnStages` no tiene consumidor en `apps/movil/lib`. Se anota para quien sea dueño del contenido (regla 00 §2: no presentar como real un dato sin procedencia) |

## No cubierto
- Ninguna animación se vio correr: ni MP4 ni dispositivo.
- La norma 5 (origen del escalado de popovers) y la 9 (asimetría) se revisaron solo en lo que el barrido muestra; no se
  recorrió pantalla por pantalla con `review-animations` completo.
- Las 6 hojas con `showModalBottomSheet` directo (identidad, conversaciones) siguen con su animación por omisión.
