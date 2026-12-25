import 'package:flutter/widgets.dart';

/// El visor de la cámara con la proporción del cuadro que entrega el sensor,
/// contenido en el espacio disponible: no se estira ni se recorta.
///
/// H5 (CORR-B, 2026-12-04): las pantallas de cámara ponen el visor en un
/// `Stack(fit: StackFit.expand)`, que le impone el tamaño exacto de la pantalla. El
/// `AspectRatio` de `CameraPreview` (`camera 0.12.1`) no puede cambiar un tamaño
/// impuesto, así que el cuadro de 9:16 se estiraba hasta la proporción de la
/// pantalla (≈ 0,51 en un iPhone dentro del área segura): todo se veía más alto y
/// más cerca. `Center` afloja ese tamaño y `AspectRatio` elige el mayor rectángulo
/// de la proporción pedida que entra: lo que se ve es exactamente lo que sale en la
/// foto, sin aumento.
class VisorSinAumento extends StatelessWidget {
  const VisorSinAumento({
    super.key,
    required this.proporcion,
    required this.child,
  });

  /// Ancho sobre alto del cuadro, ya en vertical (p. ej. 9/16 para 1920×1080).
  final double proporcion;
  final Widget child;

  @override
  Widget build(BuildContext context) => Center(
    child: AspectRatio(aspectRatio: proporcion, child: child),
  );
}

/// La proporción en vertical a partir del tamaño que informa el plugin (que viene
/// apaisado: 1920×1080). `null` o vacío ⇒ 3:4, la del sensor.
double proporcionVertical(Size? tamano) {
  if (tamano == null || tamano.isEmpty) return 3 / 4;
  final largo = tamano.longestSide;
  final corto = tamano.shortestSide;
  return corto / largo;
}

/// La proporción del cuadro según la orientación aplicada (REV-B, R-B-06): la app
/// admite apaisado en iOS y `CameraPreview` usa entonces la proporción apaisada.
double proporcionSegun(Size? tamano, Orientation orientacion) {
  final vertical = proporcionVertical(tamano);
  return orientacion == Orientation.portrait ? vertical : 1 / vertical;
}

/// [VisorSinAumento] con la proporción del sensor en la orientación actual.
class VisorDelSensor extends StatelessWidget {
  const VisorDelSensor({super.key, required this.tamano, required this.child});

  /// El tamaño que informa el plugin (apaisado, p. ej. 1920×1080).
  final Size? tamano;
  final Widget child;

  @override
  Widget build(BuildContext context) => VisorSinAumento(
    proporcion: proporcionSegun(tamano, MediaQuery.orientationOf(context)),
    child: child,
  );
}
