import 'dart:typed_data';
import 'dart:ui' as ui;

import 'package:flutter/foundation.dart' show kIsWeb;

/// El chequeo de calidad que Atlas aplica al carnet antes de subirlo (no a las
/// selfies: una selfie no tiene una proporción fija que comprobar).
///
/// Solo mide dos cosas, las mismas que Atlas: que la foto no sea diminuta, y que la
/// proporción se parezca a la de un carnet ID-1. No mira nitidez ni brillo — eso
/// Atlas tampoco lo mide por software; lo que ofrece son los consejos (dibujos) y
/// confía en que la persona los siga.
class DimensionesDeImagen {
  const DimensionesDeImagen(this.ancho, this.alto);
  final int ancho;
  final int alto;
}

/// Lado largo mínimo exigido, en píxeles. Igual al de Atlas.
const ladoLargoMinimo = 1400;

/// La proporción de un carnet ID-1 (85.6 mm × 54 mm) y su tolerancia, igual que
/// Atlas: ±12 %, para que no haya que alinear el carnet al milímetro.
const _proporcionCarnet = 85.6 / 54;
const _toleranciaProporcion = 0.12;

/// Lee solo la cabecera de la imagen para saber su tamaño, sin decodificarla
/// entera — una foto de carnet pesa varios megapíxeles y no hace falta cargarlos
/// en memoria solo para medir el lado.
Future<DimensionesDeImagen> medir(Uint8List bytes) async {
  if (kIsWeb) {
    // En la web `ImageDescriptor.width` no existe (lanza `Unsupported operation` y la
    // captura quedaba girando, EJEC-3x): se decodifica el primer cuadro y se mide.
    final codec = await ui.instantiateImageCodec(bytes);
    final cuadro = await codec.getNextFrame();
    final dimensiones = DimensionesDeImagen(
      cuadro.image.width,
      cuadro.image.height,
    );
    cuadro.image.dispose();
    codec.dispose();
    return dimensiones;
  }
  final buffer = await ui.ImmutableBuffer.fromUint8List(bytes);
  final descriptor = await ui.ImageDescriptor.encoded(buffer);
  final dimensiones = DimensionesDeImagen(descriptor.width, descriptor.height);
  descriptor.dispose();
  buffer.dispose();
  return dimensiones;
}

/// `null` si la captura pasa; si no, el mensaje que Atlas le muestra a la persona
/// para que repita la foto. [esDocumento] debe ser `true` solo para el recorte del
/// carnet que entrega el escáner; las fotos completas de cámara y las selfies no
/// tienen una proporción fija que comprobar.
String? evaluarCalidad({
  required int ancho,
  required int alto,
  required bool esDocumento,
}) {
  final ladoLargo = ancho > alto ? ancho : alto;
  if (ladoLargo < ladoLargoMinimo) {
    return 'La imagen salió muy chica. Acercá un poco el teléfono.';
  }
  if (!esDocumento) return null;

  final ladoCorto = ancho > alto ? alto : ancho;
  if (ladoCorto == 0) {
    return 'No parece el carnet entero. Repetila con los cuatro bordes a la vista.';
  }
  final proporcion = ladoLargo / ladoCorto;
  final desvio = (proporcion - _proporcionCarnet).abs() / _proporcionCarnet;
  // Los extremos son inclusivos. La comparación epsilon evita que una fracción
  // decimal representada como double convierta el ±12 % exacto en 12.000... %.
  if (desvio - _toleranciaProporcion > 1e-12) {
    return 'No parece el carnet entero. Repetila con los cuatro bordes a la vista.';
  }
  return null;
}
