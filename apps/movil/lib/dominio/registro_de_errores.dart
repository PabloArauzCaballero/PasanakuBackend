import 'dart:async';
import 'dart:math';

import 'descripcion_de_error.dart';

export 'descripcion_de_error.dart';

/// Un número al azar por arranque (UUID v4): cuenta sesiones, no reconoce a una persona.
String nuevaSesionDeErrores([Random? azar]) {
  final r = azar ?? Random.secure();
  final b = List.generate(16, (_) => r.nextInt(256));
  b[6] = b[6] & 0x0f | 0x40;
  b[8] = b[8] & 0x3f | 0x80;
  final h = b.map((x) => x.toRadixString(16).padLeft(2, '0')).join();
  return '${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-'
      '${h.substring(16, 20)}-${h.substring(20)}';
}

/// Junta los errores iguales y los manda cada tanto. Un error en bucle es **un** envío con su
/// cuenta; un arranque no manda más de [maximoDeEnvios]. **Nunca lanza**: si algo falla acá, el
/// error se pierde y la app sigue.
class RegistroDeErrores {
  RegistroDeErrores({
    required this.enviar,
    this.cada = const Duration(seconds: 5),
    this.maximoDeEnvios = 20,
  });

  final Future<void> Function(ErrorParaRegistrar) enviar;
  final Duration cada;
  final int maximoDeEnvios;

  /// En qué pantalla está la persona. La pone quien arma el enrutador; hasta entonces, el arranque.
  String Function() pantalla = () => '/arranque';

  final Map<String, ErrorParaRegistrar> _pendientes = {};
  Timer? _espera;
  int _enviados = 0;

  void anotar(Object error, StackTrace? pila) {
    try {
      final e = describirError(error, pila, pantalla());
      final previo = _pendientes[e.clave];
      if (previo != null) {
        previo.veces = min(previo.veces + 1, 1000);
        return;
      }
      if (_enviados + _pendientes.length >= maximoDeEnvios) return;
      _pendientes[e.clave] = e;
      _espera ??= Timer(cada, _vaciar);
    } on Object {
      // Registrar un error no puede causar otro.
    }
  }

  void _vaciar() {
    _espera = null;
    final lote = _pendientes.values.toList();
    _pendientes.clear();
    for (final e in lote) {
      _enviados++;
      // `Future.sync` atrapa también al que falla antes de su primer `await`.
      unawaited(Future.sync(() => enviar(e)).catchError((Object _) {}));
    }
  }
}
