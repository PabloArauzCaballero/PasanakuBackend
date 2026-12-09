import 'dart:io';
import 'dart:typed_data';

import 'package:path_provider/path_provider.dart';

/// Guarda la tarjeta de invitación (ya hecha PNG) en `cache/compartir` —la única carpeta
/// que `FileProvider` deja compartir— y devuelve la ruta. Se pisa en cada envío.
Future<String> guardarImagenDeLaTarjeta(Uint8List png) async {
  final carpeta = Directory(
    '${(await getTemporaryDirectory()).path}/compartir',
  );
  await carpeta.create(recursive: true);
  final archivo = File('${carpeta.path}/tarjeta-del-grupo.png');
  await archivo.writeAsBytes(png, flush: true);
  return archivo.path;
}
