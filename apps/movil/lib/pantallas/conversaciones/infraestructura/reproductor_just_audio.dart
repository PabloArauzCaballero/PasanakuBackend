import 'dart:async';

import 'package:just_audio/just_audio.dart';

import '../dominio/reproduccion.dart';

/// [ReproductorDeAudios] con `just_audio` (MIT). Una URL temporal por audio: si
/// cambia (venció y se pidió otra) se vuelve a cargar.
class ReproductorJustAudio implements ReproductorDeAudios {
  ReproductorJustAudio([AudioPlayer? jugador])
    : _jugador = jugador ?? AudioPlayer();

  final AudioPlayer _jugador;
  Uri? _cargada;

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
  Future<void> reproducir(Uri url) async {
    if (_cargada != url) {
      await _jugador.setUrl(url.toString());
      _cargada = url;
    } else if (_jugador.processingState == ProcessingState.completed) {
      await _jugador.seek(Duration.zero);
    }
    unawaited(_jugador.play());
  }

  @override
  Future<void> pausar() => _jugador.pause();

  @override
  Future<void> cerrar() => _jugador.dispose();
}
