# Revisión de goldens — H8.S1.M4 (dec6, 2026-12-10)

Los 64 PNG regenerados en Linux/Flutter 3.44.8 en dec4, mirados **uno por uno** en hojas de contacto (8 por hoja, a la altura de 560 px) sobre el estado de la rama dec6. «Visto» = abierta la imagen y revisado texto cortado, solapes, contraste, estados y coherencia claro/oscuro. Los datos son sintéticos.

Defectos hallados al mirar (2, ambos corregidos en esta sesión y vueltos a mirar): lámina ASO 2 con un aviso de error y cinta «DEBUG» en los goldens de la hoja de compartir.

| # | Golden | Visto | Nota |
|---|---|---|---|
| 1 | `h6-s3-m1-portada-claro-412.png` | sí | visto: portada limpia, héroe con la marca, acciones visibles |
| 2 | `h6-s3-m1-portada-oscuro-412.png` | sí | visto: portada limpia, héroe con la marca, acciones visibles |
| 3 | `h7-s2-m3-hoja-con-importe-claro-360.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 4 | `h7-s2-m3-hoja-con-importe-claro-412.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 5 | `h7-s2-m3-hoja-con-importe-claro-600.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 6 | `h7-s2-m3-hoja-con-importe-oscuro-360.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 7 | `h7-s2-m3-hoja-con-importe-oscuro-412.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 8 | `h7-s2-m3-hoja-con-importe-oscuro-600.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 9 | `h7-s2-m3-hoja-oculto-claro-360.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 10 | `h7-s2-m3-hoja-oculto-claro-412.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 11 | `h7-s2-m3-hoja-oculto-claro-600.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 12 | `h7-s2-m3-hoja-oculto-oscuro-360.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 13 | `h7-s2-m3-hoja-oculto-oscuro-412.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 14 | `h7-s2-m3-hoja-oculto-oscuro-600.png` | sí | DEFECTO corregido: cinta roja «DEBUG» en la esquina (MaterialApp de prueba); ahora `sinCintaDeDepuracion`. Mirado antes y después: tarjeta, interruptor y botón Compartir completos; importe oculto con puntos. |
| 15 | `aso_1_inicio.png` | sí | visto: lámina de 1080×1920 con titular, pantalla real dentro del marco |
| 16 | `aso_2_grupos.png` | sí | DEFECTO corregido: mostraba «No pudimos leer tus aportes» en una lámina de tienda; ahora muestra «Lo que te toca pagar» (misCuotasAbiertasProvider sintético). Mirado antes y después. |
| 17 | `aso_4_entrega.png` | sí | visto: lámina de 1080×1920 con titular, pantalla real dentro del marco |
| 18 | `aso_6_ayuda.png` | sí | visto: lámina de 1080×1920 con titular, pantalla real dentro del marco |
| 19 | `h7_activacion_dos_claro_360.png` | sí | visto: lista de tres pasos con dos hechos tachados, tarjeta de próximo aporte, sin cortes |
| 20 | `h7_activacion_dos_claro_412.png` | sí | visto: lista de tres pasos con dos hechos tachados, tarjeta de próximo aporte, sin cortes |
| 21 | `h7_activacion_dos_claro_600.png` | sí | visto: lista de tres pasos con dos hechos tachados, tarjeta de próximo aporte, sin cortes |
| 22 | `h7_activacion_dos_oscuro_360.png` | sí | visto: lista de tres pasos con dos hechos tachados, tarjeta de próximo aporte, sin cortes |
| 23 | `h7_activacion_dos_oscuro_412.png` | sí | visto: lista de tres pasos con dos hechos tachados, tarjeta de próximo aporte, sin cortes |
| 24 | `h7_activacion_dos_oscuro_600.png` | sí | visto: lista de tres pasos con dos hechos tachados, tarjeta de próximo aporte, sin cortes |
| 25 | `billetera-360-200-desplazado.png` | sí | visto: encabezado grande a 200 %, error de «Tus pasanakus» con ícono y texto |
| 26 | `h10-alta-actividad-vacia-claro-360-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 27 | `h10-alta-actividad-vacia-claro-412-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 28 | `h10-alta-actividad-vacia-claro-600-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 29 | `h10-alta-actividad-vacia-oscuro-412-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 30 | `h10-alta-actividad-vacia-oscuro-600-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 31 | `h10-alta-datos-inicial-claro-360-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 32 | `h10-alta-datos-inicial-claro-412-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 33 | `h10-alta-datos-inicial-claro-600-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 34 | `h10-alta-datos-inicial-oscuro-412-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 35 | `h10-alta-datos-inicial-oscuro-600-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 36 | `h10-alta-documento-inicial-claro-360-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 37 | `h10-alta-documento-inicial-claro-412-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 38 | `h10-alta-documento-inicial-claro-600-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 39 | `h10-alta-documento-inicial-oscuro-360-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 40 | `h10-alta-documento-inicial-oscuro-412-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 41 | `h10-alta-documento-inicial-oscuro-600-130.png` | sí | visto: asistente de alta con tipografía de cabecera, campos con etiqueta y ayuda |
| 42 | `h10-ayuda-inicio-claro-360-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 43 | `h10-ayuda-inicio-claro-412-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 44 | `h10-ayuda-inicio-claro-600-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 45 | `h10-ayuda-inicio-oscuro-360-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 46 | `h10-ayuda-inicio-oscuro-412-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 47 | `h10-ayuda-inicio-oscuro-600-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 48 | `h10-ayuda-lista-claro-600-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 49 | `h10-ayuda-lista-oscuro-600-130.png` | sí | visto: fichas de tema en carrusel (el corte del borde es el desplazamiento), tarjetas de tutorial con botón |
| 50 | `h10-grupos-mi-estado-principal-deuda-claro-360-130.png` | sí | visto: estado con deuda, botón Aportar de dos líneas a 360 sin cortar, restricción con acción |
| 51 | `h10-grupos-mi-estado-principal-deuda-claro-412-130.png` | sí | visto: estado con deuda, botón Aportar de dos líneas a 360 sin cortar, restricción con acción |
| 52 | `h10-grupos-mi-estado-principal-deuda-claro-600-130.png` | sí | visto: estado con deuda, botón Aportar de dos líneas a 360 sin cortar, restricción con acción |
| 53 | `h10-grupos-mi-estado-principal-deuda-oscuro-412-130.png` | sí | visto: estado con deuda, botón Aportar de dos líneas a 360 sin cortar, restricción con acción |
| 54 | `h10-grupos-mi-estado-principal-deuda-oscuro-600-130.png` | sí | visto: estado con deuda, botón Aportar de dos líneas a 360 sin cortar, restricción con acción |
| 55 | `h10-portada-principal-claro-600-130.png` | sí | visto: portada en 600 dp; el borde inferior se desvanece contra los botones (dec5) |
| 56 | `h10-portada-principal-oscuro-600-130.png` | sí | visto: portada en 600 dp; el borde inferior se desvanece contra los botones (dec5) |
| 57 | `h8-alta-oscuro-paso-3-360-130.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 58 | `h8-alta-oscuro-paso-3-abajo-360-130-campos-responsive.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 59 | `h8-alta-oscuro-paso-4-360-130-scroll-restablecido.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 60 | `h8-alta-oscuro-paso-4-abajo-360-130-scroll-restablecido.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 61 | `h8-alta-oscuro-paso-5-360-130-scroll-restablecido.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 62 | `h8-ayuda-oscura-360-130-inicio.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 63 | `h8-grupos-mi-estado-deuda-oscuro-360-130-acciones.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
| 64 | `h8-grupos-mi-estado-deuda-oscuro-360-130-inicio.png` | sí | visto: tema oscuro, contraste del texto y de los botones correcto |
