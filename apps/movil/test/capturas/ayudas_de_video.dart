import 'dart:io';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Video de movimiento desde un test (H5): cada cuadro se pinta de verdad (`pump` con el paso
/// de un cuadro) y se escribe como PNG numerado; `ffmpeg` los une en un MP4 H.264.
/// NO son goldens de comparación: no hace falta `--update-goldens` ni se versiona un PNG
/// (solo el MP4 resultante, chico, vive en `evidencia/movimiento/`).
///
/// Dónde caen los cuadros: `$AY_CUADROS` (por defecto `/tmp/aportaya-cuadros`).
/// Dónde cae el MP4: `$AY_VIDEOS` (si no está definida, solo se escriben los cuadros).
const cuadrosPorSegundo = 30;
const pasoDeCuadro = Duration(microseconds: 1000000 ~/ cuadrosPorSegundo);

class _EscritorDeCuadros extends GoldenFileComparator {
  _EscritorDeCuadros(this.carpeta);
  final Directory carpeta;

  @override
  Future<bool> compare(Uint8List imageBytes, Uri golden) async {
    await update(golden, imageBytes);
    return true;
  }

  @override
  Future<void> update(Uri golden, Uint8List imageBytes) async {
    final archivo = File('${carpeta.path}/${golden.pathSegments.last}');
    await archivo.parent.create(recursive: true);
    await archivo.writeAsBytes(imageBytes);
  }
}

/// Graba [duracion] a [cuadrosPorSegundo] y escribe `<nombre>.mp4`. [antes] corre con el
/// primer cuadro ya pintado (para tocar algo y que arranque la animación). [alCuadro] corre
/// antes de pintar cada cuadro (gestos con el dedo, por ejemplo): recibe el índice.
Future<Directory> grabarVideo(
  WidgetTester tester, {
  required String nombre,
  required Duration duracion,
  Future<void> Function()? antes,
  Future<void> Function(int cuadro)? alCuadro,
  Finder? fotografiar,
}) async {
  final raiz = Platform.environment['AY_CUADROS'] ?? '/tmp/aportaya-cuadros';
  final carpeta = Directory('$raiz/$nombre');
  if (carpeta.existsSync()) carpeta.deleteSync(recursive: true);
  carpeta.createSync(recursive: true);
  final previo = goldenFileComparator;
  goldenFileComparator = _EscritorDeCuadros(carpeta);
  addTearDown(() => goldenFileComparator = previo);

  final donde = fotografiar ?? find.byType(MaterialApp);
  Future<void> foto(int i) => expectLater(
    donde,
    matchesGoldenFile('c${i.toString().padLeft(4, '0')}.png'),
  );

  if (antes != null) await antes();
  // El primer cuadro tiene que estar pintado (un `pump` de 0 ms no avanza el reloj).
  await tester.pump();
  final total = duracion.inMicroseconds ~/ pasoDeCuadro.inMicroseconds;
  for (var i = 0; i <= total; i++) {
    if (alCuadro != null) await alCuadro(i);
    await foto(i);
    await tester.pump(pasoDeCuadro);
  }

  final destino = Platform.environment['AY_VIDEOS'];
  if (destino == null) return carpeta;
  final r = await tester.runAsync(() async {
    await Directory(destino).create(recursive: true);
    // Ancho y alto pares (H.264 yuv420p), sin tocar la imagen: se rellena con el fondo.
    return Process.run('ffmpeg', [
      '-v',
      'error',
      '-y',
      '-framerate',
      '$cuadrosPorSegundo',
      '-i',
      '${carpeta.path}/c%04d.png',
      '-vf',
      'pad=ceil(iw/2)*2:ceil(ih/2)*2',
      '-c:v',
      'libx264',
      '-pix_fmt',
      'yuv420p',
      '-crf',
      '20',
      '-movflags',
      '+faststart',
      '$destino/$nombre.mp4',
    ]);
  });
  expect(r!.exitCode, 0, reason: 'ffmpeg: ${r.stderr}');
  return carpeta;
}

/// Índices de cuadro cuyo PNG difiere del anterior: cero = no se movió nada.
Future<List<int>> cuadrosQueCambian(WidgetTester t, Directory carpeta) async {
  final r = await t.runAsync(() async {
    final archivos = carpeta.listSync().whereType<File>().toList()
      ..sort((a, b) => a.path.compareTo(b.path));
    final cambian = <int>[];
    Uint8List? previo;
    for (var i = 0; i < archivos.length; i++) {
      final actual = await archivos[i].readAsBytes();
      if (previo != null && !_iguales(previo, actual)) cambian.add(i);
      previo = actual;
    }
    return cambian;
  });
  return r!;
}

bool _iguales(Uint8List a, Uint8List b) {
  if (a.length != b.length) return false;
  for (var i = 0; i < a.length; i++) {
    if (a[i] != b[i]) return false;
  }
  return true;
}
