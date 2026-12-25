import 'dart:async';

import '../../../dominio/puertos/grabadora_de_audio.dart';

export '../../../dominio/puertos/grabadora_de_audio.dart';

/// Tope del contrato para un audio (`subirAdjunto`: 5 minutos).
const topeDeAudio = Duration(minutes: 5);

typedef Reloj = DateTime Function();
typedef Tic = Timer Function(Duration, void Function(Timer));

/// Lo que pasó al intentar grabar o terminar.
sealed class ResultadoDeGrabacion {
  const ResultadoDeGrabacion();
}

class SinPermisoDeMicrofono extends ResultadoDeGrabacion {
  const SinPermisoDeMicrofono();
}

class Grabando extends ResultadoDeGrabacion {
  const Grabando();
}

class AudioListo extends ResultadoDeGrabacion {
  const AudioListo(this.audio);
  final AudioGrabado audio;
}

/// Maneja una grabación sobre el puerto: permiso, tiempo transcurrido (cada
/// segundo) y el **tope de 5 minutos**: al llegar, corta sola y entrega el audio
/// por [alTope] para que se envíe.
class ControlDeGrabacion {
  ControlDeGrabacion(
    this._grabadora, {
    required this.alTope,
    Reloj? reloj,
    Tic? tic,
  }) : _reloj = reloj ?? DateTime.now,
       _tic = tic ?? Timer.periodic;

  final GrabadoraDeAudio _grabadora;
  final void Function(AudioListo) alTope;
  final Reloj _reloj;
  final Tic _tic;
  DateTime? _inicio;
  Timer? _timer;
  final _transcurrido = StreamController<Duration>.broadcast();

  bool get grabando => _inicio != null;
  Stream<Duration> get transcurrido => _transcurrido.stream;

  Future<ResultadoDeGrabacion> empezar() async {
    if (grabando) return const Grabando();
    final permiso = await _grabadora.pedirPermiso();
    if (permiso != PermisoDeMicrofono.concedido) {
      return const SinPermisoDeMicrofono();
    }
    await _grabadora.empezar();
    _inicio = _reloj();
    _timer = _tic(const Duration(seconds: 1), (_) => _alTic());
    return const Grabando();
  }

  void _alTic() {
    final inicio = _inicio;
    if (inicio == null) return;
    final pasado = _reloj().difference(inicio);
    if (!_transcurrido.isClosed) _transcurrido.add(pasado);
    if (pasado >= topeDeAudio) {
      unawaited(
        terminar().then((r) {
          if (r is AudioListo) alTope(r);
        }),
      );
    }
  }

  /// Detiene y devuelve el audio (acotado a 5 min), o `null` si no había nada.
  Future<ResultadoDeGrabacion?> terminar() async {
    final inicio = _inicio;
    if (inicio == null) return null;
    _parar();
    final bytes = await _grabadora.detener();
    if (bytes == null || bytes.isEmpty) return null;
    var dur = _reloj().difference(inicio);
    if (dur > topeDeAudio) dur = topeDeAudio;
    return AudioListo(
      AudioGrabado(
        bytes: bytes,
        nombre: 'audio.m4a',
        duracionMs: dur.inMilliseconds < 1 ? 1 : dur.inMilliseconds,
      ),
    );
  }

  Future<void> cancelar() async {
    if (_inicio == null) return;
    _parar();
    await _grabadora.cancelar();
  }

  void _parar() {
    _inicio = null;
    _timer?.cancel();
    _timer = null;
  }

  Future<void> cerrar() async {
    await cancelar();
    await _transcurrido.close();
  }
}
