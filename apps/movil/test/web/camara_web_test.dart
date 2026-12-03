@TestOn('browser')
library;

import 'package:aportaya_movil/infraestructura/camara_en_vivo_plugin.dart';
import 'package:camera/camera.dart';
import 'package:flutter_test/flutter_test.dart';

/// EJEC-3x H1.S2.M3b — la prueba de vida pide la cámara frontal CON detección de
/// rostro. El formato del video se elegía con `Platform.isIOS` (`dart:io`), que en
/// la web lanza `Unsupported operation`: la cámara no arrancaba y la pantalla quedaba
/// en «Buscando tu cara…» con «Tomar ahora» apagado para siempre (recorrido real,
/// evidencia h1x-paso1). En la web no hay detector: va JPEG. Corre con
/// `--platform chrome`.
void main() {
  test('correcto: sin detección, JPEG', () {
    expect(formatoDelVideo(conDeteccion: false), ImageFormatGroup.jpeg);
  });

  test('límite: con detección pedida en la web no lanza y va JPEG', () {
    expect(formatoDelVideo(conDeteccion: true), ImageFormatGroup.jpeg);
  });
}
