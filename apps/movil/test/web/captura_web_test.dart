@TestOn('browser')
library;

import 'dart:ui' as ui;

import 'package:aportaya_movil/pantallas/identidad/dominio/captura_desde_archivo.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/capturas_del_expediente.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:image_picker/image_picker.dart' show XFile;

/// EJEC-3x H1.S2.M3a — en Flutter web la cámara y la galería devuelven una URL
/// `blob:`, no una ruta de disco. Antes, la captura del KYC la leía con `dart:io`
/// `File`, que en la web lanza `Unsupported operation`: la excepción no se atrapaba
/// y «Tomar foto» / «Elegir de la galería» quedaban girando para siempre (visto en
/// el recorrido real, evidencia h1x-paso1). Corre con `--platform chrome`.
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  Future<String> fotoEnBlob(int ancho, int alto) async {
    final grabadora = ui.PictureRecorder();
    ui.Canvas(grabadora).drawRect(
      ui.Rect.fromLTWH(0, 0, ancho.toDouble(), alto.toDouble()),
      ui.Paint()..color = const ui.Color(0xFF808080),
    );
    final img = await grabadora.endRecording().toImage(ancho, alto);
    final png = await img.toByteData(format: ui.ImageByteFormat.png);
    // Lo mismo que entrega `image_picker`/`camera` en la web: un XFile sobre un blob.
    final archivo = XFile.fromData(
      png!.buffer.asUint8List(),
      mimeType: 'image/png',
      name: 'foto.png',
    );
    return archivo.path;
  }

  test('correcto: una foto 1080p en una URL blob se lee y se acepta', () async {
    final ruta = await fotoEnBlob(1920, 1080);
    expect(ruta, startsWith('blob:'));
    final evaluacion = await evaluarCapturaDesdeArchivo(
      ruta,
      recortadaAlCarnet: false,
    );
    expect(evaluacion.rechazo, isNull);
    expect(evaluacion.captura.ancho, 1920);
    expect(evaluacion.captura.alto, 1080);
  });

  test(
    'límite: una foto chica en blob se lee y se rechaza con motivo, sin colgar',
    () async {
      final ruta = await fotoEnBlob(1280, 720);
      final evaluacion = await evaluarCapturaDesdeArchivo(
        ruta,
        recortadaAlCarnet: false,
      );
      expect(evaluacion.rechazo, contains('muy chica'));
    },
  );

  test('inválido: borrar la copia local de un blob no lanza', () async {
    final ruta = await fotoEnBlob(16, 16);
    await expectLater(eliminarRutaLocal(ruta), completes);
  });
}
