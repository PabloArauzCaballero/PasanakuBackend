import 'dart:io';

import 'package:record/record.dart';

import '../dominio/puertos/grabadora_de_audio.dart';

/// [GrabadoraDeAudio] con el plugin `record` (BSD-3): AAC-LC mono a 64 kb/s, que
/// el servidor detecta como M4A/AAC (contrato: audio hasta 5 MB y 5 minutos).
/// Archivo en el temporal del sistema; se borra después de leerlo.
class GrabadoraDeAudioRecord implements GrabadoraDeAudio {
  GrabadoraDeAudioRecord([AudioRecorder? grabadora])
    : _grabadora = grabadora ?? AudioRecorder();

  final AudioRecorder _grabadora;
  String? _ruta;

  @override
  Future<PermisoDeMicrofono> pedirPermiso() async {
    try {
      return await _grabadora.hasPermission()
          ? PermisoDeMicrofono.concedido
          : PermisoDeMicrofono.denegado;
    } on Object {
      return PermisoDeMicrofono.denegado;
    }
  }

  @override
  Future<void> empezar() async {
    final dir = await Directory.systemTemp.createTemp('chat_audio');
    final ruta = '${dir.path}/audio.m4a';
    _ruta = ruta;
    await _grabadora.start(
      const RecordConfig(bitRate: 64000, numChannels: 1),
      path: ruta,
    );
  }

  @override
  Future<List<int>?> detener() async {
    final ruta = await _grabadora.stop() ?? _ruta;
    _ruta = null;
    if (ruta == null) return null;
    final archivo = File(ruta);
    if (!archivo.existsSync()) return null;
    final bytes = await archivo.readAsBytes();
    await archivo.parent.delete(recursive: true);
    return bytes;
  }

  @override
  Future<void> cancelar() async {
    await _grabadora.cancel();
    final ruta = _ruta;
    _ruta = null;
    if (ruta != null) {
      final dir = File(ruta).parent;
      if (dir.existsSync()) await dir.delete(recursive: true);
    }
  }
}
