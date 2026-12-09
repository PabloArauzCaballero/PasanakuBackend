# Videos de movimiento de H5 — 2026-12-09

Generados con `AY_VIDEOS=<carpeta> flutter test test/capturas/movimiento/videos_de_piezas_test.dart`
(arnés `apps/movil/test/capturas/ayudas_de_video.dart`): cada cuadro se pinta de verdad a 30 fps,
se escribe como PNG y `ffmpeg` (libx264, yuv420p) los une. Flutter 3.44.8, Linux, fuentes reales,
tokens del tema, dpr 2. Normal y con «reducir movimiento» (señal de plataforma o `MediaQuery`),
tema claro y oscuro: 4 variantes por pieza.

**Los MP4 NO están en git**: `.gitignore` los excluye y `scripts/ci/sin_capturas.sh` rechaza agregarlos.
Quedan en `evidencia/movimiento/*.mp4` del contenedor de la sesión; se regeneran con el comando de arriba.
Lista con tamaño, duración y huella: `videos-h5-huellas.txt`.

| Pieza (fila del plan) | Qué se ve | Mirado (cuadros extraídos con ffmpeg y vistos) |
|---|---|---|
| `rodillo__*` (H5.S2.M2) | `1.240,50 → 1.258,75`: solo giran las casillas que cambian (`58,75`), las demás quietas; termina en el importe real | Normal: cuadro 4 con las cifras desplazadas; reducido: salta de una vez |
| `barra__*` (H5.S2.M4) | Inicio → Perfil; a los 0,3 s se cambia de idea hacia Grupos y luego Movimientos: la píldora conserva la velocidad (interrumpible) | Normal: píldora entre casilleros; reducido: salta sin recorrido |
| `refresco__*` (H5.S2.M6) | Tirar con el dedo: la marca se dibuja al ritmo del dedo; suelta, gira mientras dura `alRefrescar`, se cierra al responder | Normal: marca girada en el cuadro 40; reducido: la marca queda derecha y quieta |
| `exito-de-aporte__*` (H5.S2.M8) | Marca que crece, tilde que se dibuja y chorro de confeti (≤ 900 ms) | Normal: confeti y tilde; reducido: marca con tilde entero, sin confeti |
| `hoja-con-gesto__*` (H5.S2.M5) | `HojaDeConfirmacion`: entra, se arrastra poco y vuelve, se arrastra más allá del umbral y se cierra | Normal: entra deslizando y el fondo se atenúa; reducido: aparece de una vez, el arrastre sigue al dedo |

## Hallazgo corregido al grabar (producto)
`CelebracionDeExito` pintaba el tilde con `brandTexto`, que vale **igual** que el relleno `brand` del
círculo (`#1C5A3A` claro, `#7CBE9C` oscuro): tilde verde sobre verde, invisible en ambos temas.
Corregido a `sobreVerdeSolido` (el par «texto sobre verde» del botón primario). Prueba nueva
`el tilde se distingue del círculo (claro|oscuro)` en `celebracion_de_exito_test.dart`: falla sin el
arreglo (mutante: «Expected … sobreVerdeSolido») y pasa con él.

## No cubierto
Dispositivo real (háptico, 60/120 Hz, gama baja). La hoja usa la física del modal de Material: el
rebote es el de Flutter, no un resorte propio de la marca. El video del refresco es de la pieza
aislada, no de una pantalla de la app (ninguna la usa todavía).

## Héroe del grupo (H5.S2.M3) — 2026-12-09 (dec3-b2)
`heroe-del-grupo__normal|reducido__claro|oscuro.mp4` (`test/capturas/movimiento/videos_de_piezas_test.dart`, 700 ms a 30 fps, 360×640): normal, el nombre de la tarjeta crece hasta el título grande y la página entra con fundido; reducido (señal de plataforma `disableAnimations`, no `MediaQuery`: la ruta empujada cuelga del `Navigator`, por encima del `home`), el título aparece de una vez. Cuadros mirados con ffmpeg. Huellas en `docs/trabajo/2026-12-09-dec3-rediseno-b2/evidencia/h5-s2-m3-videos-heroe.txt`.
