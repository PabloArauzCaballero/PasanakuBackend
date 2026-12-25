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
  ReproductorJustAudio([AudioPlayer? jugador])
    : _jugador = jugador ?? AudioPlayer();

  final AudioPlayer _jugador;
  Directory? _carpeta;

  @override
  Stream<EstadoDeReproduccion> get estados =>
      _jugador.playerStateStream.asyncMap(
        (s) => EstadoDeReproduccion(
          reproduciendo:
              s.playing && s.processingState != ProcessingState.completed,
          cargando:
              s.processingState == ProcessingState.loading ||
              s.processingState == ProcessingState.buffering,
          posicion: _jugador.position,
        ),
      );

  @override
  Future<void> cargar(Uint8List bytes, {required String tipo}) async {
    if (kIsWeb) {
      await _jugador.setUrl(
        Uri.dataFromBytes(bytes, mimeType: tipo).toString(),
      );
    } else {
      final carpeta = _carpeta ??= await (await getTemporaryDirectory())
          .createTemp('audio');
      final archivo = File('${carpeta.path}/audio.${extensionDeAudio(tipo)}');
      await archivo.writeAsBytes(bytes, flush: true);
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
    await _jugador.dispose();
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
