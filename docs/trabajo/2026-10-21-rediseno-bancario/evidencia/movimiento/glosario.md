# Vocabulario común de movimiento (H5.S1.M2)

Un solo nombre por efecto, tomado del código: `packages/diseno_flutter/lib/atomos/movimiento.dart` (clase `Movimiento`).
No existe una segunda copia con otro nombre (lo dice la propia clase). Todo valor se consulta con `duracion(context, …)`,
que devuelve `Duration.zero` con movimiento reducido.

| Nombre | Valor | Qué es | Dónde se usa (pieza) |
|---|---|---|---|
| `micro` | 120 ms | Respuesta al dedo: hover, apretar, color de estado | `hundido_al_tocar`, `hoja_de_seleccion`, `entrada_del_menu` |
| `cambioDeEstado` | 150 ms | Contracción/expansión de un indicador de estado | `chip_elegible`, `fila_de_seleccion`, `barra_de_puntos` |
| `tildeDeValidez` | 160 ms | Tilde al validar un campo | `decoracion_de_campo`, `fila_de_seleccion`, `barra_pestanas` |
| `entrada` | 220 ms | Algo aparece o cambia de forma en su lugar | `saldo_de_la_recarga`, `capa_de_bloqueo`, `rama_con_transicion` |
| `pagina` / `paginaDeVuelta` | 300 / 240 ms | Pantalla que llega / que se va (la salida es más corta) | `pantalla_tour`, `transicion_de_paso_alta`, `transicion_de_eje`, `transicion_de_marca` |
| `ataqueDelToque` + `resorte` | 110 ms + resorte | Botón hundible: baja y se suelta al resorte | `hundido_al_tocar` (el resorte); `ataqueDelToque` no se referencia por nombre fuera de la clase |
| `pasoEscalonado` | 30 ms | Separación de una entrada escalonada | Definida pero sin uso por nombre: `lista_de_movimientos` escribe 30 ms literal en `AparicionEscalonada(escalon:)` (el valor por omisión del widget es 45 ms). Deriva a unificar |
| `escalonDePortada` / `entradaDePortada` | 40 / 220 ms | Entrada escalonada de la portada | `pantalla_portada` |
| `ocultarSaldo` + `desenfoqueDeSaldo` | 160 ms, sigma 6 | Ocultar/mostrar saldo con desenfoque y fundido | `encabezado_de_saldo` |
| `resorteCritico` | k≈322, c≈35,9 (ζ=1) | Indicadores que se deslizan, hojas que se acomodan | `barra_pestanas` |
| `resorteConImpulso` | k≈439, c≈33,5 (ζ=0,8) | Solo tras un gesto con velocidad | Sin uso en pantallas: solo `test/unidad/movimiento_test.dart` fija sus constantes |
| `celebracionDeAlta` | 360 ms | Trazado de la marca de cuenta creada | `celebracion_de_exito`, `marco_de_escaneo` |
| `popDeCaptura` / `destelloDeCaptura` | 200 / 500 ms | Confirmar una captura guardada | `paso_capturas`, `tarjeta_de_captura` / `pantalla_prueba_de_vida` |
| `sacudidaDeCredencial` | 300 ms | Tres oscilaciones al rechazar credenciales | `sacudida_de_credenciales` |
| `cambioDeCuentaAtras` | 140 ms | Cambio del número de una cuenta regresiva | `cuenta_atras_grande` |
| `reintento` | 400 ms | Giro del icono de reintento | `estado_error` |
| `brillo` / `pausaDelBrillo` | 1100 / 4200 ms | Brillo que cruza un botón principal y su pausa | `latido_de_espera`, `esqueleto_brillante`, `superficie_viva` |
| `saleCandado` | 160 ms | Salida de la cubierta de sesión | `capa_de_bloqueo` |
| `corrimiento` | 30 px | Desplazamiento lateral al entrar una pantalla | `transicion_de_eje`, `transicion_de_paso_alta` |
| `llega` / `sale` / `pareja` | Cubic(0.05,0.7,0.1,1) / Cubic(0.3,0,0.8,0.15) / easeInOutCubic | Curvas: lo que entra desacelera, lo que sale acelera, lo que va y vuelve | todas |

Regla de oro: ≤ 320 ms si lo dispara la persona; nada escala la pantalla entera.
Fuente: `movimiento.dart` y `git grep -lE "Movimiento\.<nombre>\b" -- apps/movil/lib packages/diseno_flutter/lib` (2026-12-08); la columna «Dónde» es esa salida, sin el catálogo.
