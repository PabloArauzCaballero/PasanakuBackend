# H5 — Por qué la cámara del alta se ve «con mucho zoom»

Verificado contra el código del plugin **instalado** (`apps/movil/pubspec.lock`: `camera 0.12.1`,
`camera_avfoundation 0.10.3+1`, `camera_android_camerax 0.7.5+1`, en `~/.pub-cache`). Sin teléfono:
todo lo de abajo sale de leer el código y de aritmética, no de una medición en el dispositivo.

## Qué cámara ve Pablo

- **Carnet en iOS**: el escáner del sistema (VisionKit, `infraestructura/escaner_de_documentos.dart`,
  `pasos_alta/sacar_captura.dart`). Es UI de Apple: no la controlamos. La cámara de la app
  (`pantalla_camara.dart`) solo aparece si el escáner no existe.
- **Rostro (prueba de vida)**: cámara frontal propia (`CamaraEnVivoPlugin` + `pantalla_prueba_de_vida.dart`).
  Es la que con más probabilidad describe Pablo.

## Tres causas que se suman

1. **El visor se estira a la proporción de la pantalla.** `CameraPreview` (`camera-0.12.1/lib/src/camera_preview.dart:28`)
   envuelve la textura en un `AspectRatio(1 / controller.value.aspectRatio)`. Pero las dos pantallas lo
   ponen en un `Stack(fit: StackFit.expand)` (`pantalla_camara.dart:177`, `pantalla_prueba_de_vida.dart:166`),
   que le **impone** el tamaño de la pantalla: un `AspectRatio` con restricciones exactas no puede cambiar
   su tamaño y la textura se estira. En un iPhone de 390 × 844 pt, dentro del área segura (≈ 390 × 763),
   la caja es 0,511 y el cuadro 9:16 = 0,5625: la imagen queda **≈ 10 % más alta** de lo real.
2. **El preset es 16:9 y recorta el sensor 4:3.** `ResolutionPreset.veryHigh`:
   - iOS → `AVCaptureSession.Preset.hd1920x1080` (`camera_avfoundation/.../DefaultCamera.swift:296-299`);
   - Android → `boundSize 1920×1080` + `AspectRatio.ratio16To9` (`camera_android_camerax/lib/src/android_camera_camerax.dart:1559-1561`).
   Un sensor 4:3 recortado a 16:9 pierde el 25 % del lado corto, que en vertical es el **ancho**: frente a la
   cámara del sistema en modo foto (4:3), todo se ve ≈ 1,33 veces más grande.
3. **La guía pide acercarse de más.** El óvalo de la prueba de vida ocupaba ~49 % del ancho
   (`silueta_de_cara.dart`: lienzo al 78 %, óvalo 190/300), mientras que el juez acepta una cara desde el
   28 % (`JuezDePose.anchoMinimoDeFrente`). La persona acerca el teléfono hasta llenar el óvalo: su cara
   termina ocupando media pantalla. En la cámara del carnet el marco ocupaba 86 % del ancho: ~10 cm, por
   debajo del foco mínimo de la cámara principal de varios iPhone.

## Qué se cambió

| Causa | Cambio | Dónde |
|---|---|---|
| 1 | El visor se dibuja con su proporción, contenido (`Center` + `AspectRatio`): sin estirar ni recortar | `infraestructura/visor_sin_aumento.dart`, `camara_en_vivo_plugin.dart` (`vista()`) |
| 3 | Óvalo del rostro de ~49 % a ~39 % del ancho (sigue > 28 % del juez) | `pasos_alta/silueta_de_cara.dart` |
| 3 | Marco del carnet sobre la cámara de 86 % a 74 % del ancho (la tarjeta del carrusel no cambia) | `pasos_alta/guia_de_encuadre.dart` |

## Qué NO se cambió (y por qué)

**Causa 2, el preset 16:9.** El plugin no ofrece ningún preset 4:3 con más de 1400 px de lado largo (el
mínimo de calidad, `calidad_de_captura.dart:20`): en iOS solo `medium` (640×480) y `max` son 4:3.
- `max` en la prueba de vida manda al `startImageStream` cuadros de hasta 12 MP (BGRA ≈ 48 MB por cuadro)
  para el detector: inviable en el teléfono.
- `max` en la cámara del carnet daría fotos de 12 a 50 MP sin compresión previa (no hay compresión en
  `captura_desde_archivo.dart`), y el servidor corta en 8 MB (`servicios/identidad/.../application.yml`,
  `max-file-size: 8MB`).
Queda como riesgo residual y decisión para después de ver TestFlight 4: si con 1 y 3 el visor todavía se
siente cerrado, el paso siguiente es `max` + compresión antes de subir (dependencia nueva, regla 90.4.2).
