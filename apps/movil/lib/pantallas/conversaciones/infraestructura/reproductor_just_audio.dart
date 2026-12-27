import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:just_audio/just_audio.dart';
import 'package:path_provider/path_provider.dart';

import '../dominio/reproduccion.dart';

/// [ReproductorDeAudios] con `just_audio` (MIT). El audio va a un archivo temporal, porque el
/// reproductor de iOS solo abre archivos, y se borra al cerrar: es una conversación privada. En
/// la web no hay archivos: va dentro de la propia dirección.
class ReproductorJustAudio implements ReproductorDeAudios {
  ReproductorJustAudio({
    AudioPlayer? jugador,
    this._temporales = getTemporaryDirectory,
  }) : _jugador = jugador ?? AudioPlayer();

  final AudioPlayer _jugador;
  final Future<Directory> Function() _temporales;
  Directory? _carpeta;
  bool _cerrado = false;

  /// Cada cuánto avanza la barra mientras suena.
  static const _paso = Duration(milliseconds: 200);

  /// La carpeta de los audios, vaciada la primera vez que se usa desde que arrancó la app: si el
  /// sistema la cerró de golpe, puede haber quedado alguno.
  static final _raices = <String, Future<Directory>>{};
  static Future<Directory> _raizEn(Directory temporales) =>
      _raices.putIfAbsent(temporales.path, () async {
        final raiz = Directory('${temporales.path}/audios-del-chat');
        if (await raiz.exists()) await raiz.delete(recursive: true);
        return raiz.create(recursive: true);
      });

  @override
  Stream<EstadoDeReproduccion> get estados => Stream.multi((salida) {
    // El estado avisa cuándo empieza y termina; la posición, cómo avanza en el medio.
    final escuchas = [
      _jugador.playerStateStream.listen((_) => salida.add(_ahora())),
      _jugador
          .createPositionStream(minPeriod: _paso, maxPeriod: _paso)
          .listen((_) => salida.add(_ahora())),
    ];
    salida.onCancel = () => Future.wait([for (final e in escuchas) e.cancel()]);
  });

  EstadoDeReproduccion _ahora() {
    final fase = _jugador.processingState;
    return EstadoDeReproduccion(
      reproduciendo: _jugador.playing && fase != ProcessingState.completed,
      cargando:
          fase == ProcessingState.loading || fase == ProcessingState.buffering,
      posicion: _jugador.position,
    );
  }

  @override
  Future<void> cargar(Uint8List bytes, {required String tipo}) async {
    if (kIsWeb) {
      await _jugador.setUrl(
        Uri.dataFromBytes(bytes, mimeType: tipo).toString(),
      );
    } else {
      final carpeta = _carpeta ??= await (await _raizEn(
        await _temporales(),
      )).createTemp('audio');
      // Se fue del hilo mientras se guardaba: no queda nada en el teléfono.
      if (_cerrado) return _borrar();
      final archivo = File('${carpeta.path}/audio.${extensionDeAudio(tipo)}');
      await archivo.writeAsBytes(bytes, flush: true);
      if (_cerrado) return _borrar();
      await _jugador.setFilePath(archivo.path);
    }
    unawaited(_jugador.play());
  }

  @override
  Future<void> seguir() async {
    if (_jugador.processingState == ProcessingState.completed) {
      await _jugador.seek(Duration.zero);
    }
    unawaited(_jugador.play());
  }

  @override
  Future<void> pausar() => _jugador.pause();

  @override
  Future<void> cerrar() async {
    _cerrado = true;
    await _jugador.dispose();
    await _borrar();
  }

  Future<void> _borrar() async {
    try {
      await _carpeta?.delete(recursive: true);
    } on FileSystemException {
      // El sistema limpia los temporales igual.
    }
  }
}

/// iOS decide cómo abrir el archivo por su extensión.
String extensionDeAudio(String tipo) => switch (tipo.split(';').first.trim()) {
  'audio/mpeg' => 'mp3',
  'audio/ogg' => 'ogg',
  'audio/webm' => 'webm',
  'audio/wav' || 'audio/x-wav' => 'wav',
  'audio/aac' => 'aac',
  _ => 'm4a',
};
