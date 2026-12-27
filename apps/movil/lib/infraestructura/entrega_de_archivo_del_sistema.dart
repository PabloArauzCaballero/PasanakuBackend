import 'dart:io';

import 'package:flutter/foundation.dart';
import 'package:flutter/services.dart';
import 'package:image_picker/image_picker.dart' show XFile;
import 'package:path_provider/path_provider.dart';

import '../dominio/puertos/entrega_de_archivo.dart';

/// En la web, `XFile.saveTo` descarga (no hace falta un paquete nuevo). En el teléfono el
/// archivo pasa por `cache/compartir`, la única carpeta que la app comparte, y de ahí a la
/// hoja del sistema por el mismo canal que la invitación.
class EntregaDeArchivoDelSistema implements EntregaDeArchivo {
  const EntregaDeArchivoDelSistema([
    this._canal = const MethodChannel('bo.aportaya/compartir'),
  ]);

  final MethodChannel _canal;

  @override
  Future<bool> entregar({
    required String nombre,
    required String tipo,
    required Uint8List bytes,
  }) async {
    if (kIsWeb) {
      await XFile.fromData(bytes, name: nombre, mimeType: tipo).saveTo(nombre);
      return true;
    }
    try {
      final carpeta = await _carpeta();
      await carpeta.create(recursive: true);
      await _borrarAnteriores(carpeta);
      final archivo = File('${carpeta.path}/$nombre');
      await archivo.writeAsBytes(bytes, flush: true);
      return await _canal.invokeMethod<bool>('archivo', {
            'ruta': archivo.path,
            'tipo': tipo,
          }) ??
          false;
    } on PlatformException {
      return false;
    } on MissingPluginException {
      return false;
    } on FileSystemException {
      return false;
    }
  }

  Future<Directory> _carpeta() async =>
      Directory('${(await getTemporaryDirectory()).path}/compartir');

  @override
  Future<void> descartar() async {
    if (kIsWeb) return;
    try {
      final carpeta = await _carpeta();
      if (await carpeta.exists()) await _borrarAnteriores(carpeta);
    } on MissingPluginException {
      return;
    } on FileSystemException {
      return;
    }
  }

  /// Un extracto no se queda guardado en la app: el siguiente borra al anterior.
  Future<void> _borrarAnteriores(Directory carpeta) async {
    await for (final viejo in carpeta.list()) {
      if (viejo is File &&
          viejo.uri.pathSegments.last.startsWith('extracto-')) {
        await viejo.delete();
      }
    }
  }
}
