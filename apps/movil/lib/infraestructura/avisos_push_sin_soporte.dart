import 'dart:async';

import '../dominio/puertos/avisos_push.dart';

/// **Sin push, explícito**: la app web espejo (`construir-movil-web.sh`) no tiene
/// configuración web de Firebase ni service worker de mensajería. `token()` devuelve
/// `null` —el mismo "sin registrar" que declara el puerto— y `toques` nunca emite. La
/// bandeja del servidor sigue siendo la fuente de verdad (ADR-035).
class AvisosPushSinSoporte implements AvisosPush {
  AvisosPushSinSoporte();

  final _toques = StreamController<String>.broadcast();

  @override
  Future<String?> token() async => null;

  @override
  Stream<String> get toques => _toques.stream;

  @override
  Stream<String> get campanasTocadas => const Stream.empty();
}
