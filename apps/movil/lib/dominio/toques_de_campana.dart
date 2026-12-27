import 'dart:async';

import 'package:aportaya_cliente_notificaciones/aportaya_cliente_notificaciones.dart';
import 'package:dio/dio.dart';

/// CU-182 · le informa a `notificaciones` que la persona tocó un aviso comercial.
///
/// Solo cuenta para quien lo recibió, así que espera a que haya sesión: el toque que abre
/// la app desde cerrada llega antes de ingresar. Uno por aviso; si no se puede informar, no
/// se cuenta y nadie se entera. La navegación no depende de esto.
class ToquesDeCampana {
  ToquesDeCampana({required this.toques, required this.dio});

  final Stream<String> toques;
  final Dio Function() dio;

  static final _id = RegExp(
    r'^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$',
    caseSensitive: false,
  );

  final _vistos = <String>{};
  final _pendientes = <String>[];
  StreamSubscription<String>? _suscripcion;
  bool _conSesion = false;

  void iniciar() {
    _suscripcion ??= toques.listen(_alTocar, onError: (Object _) {});
  }

  void conSesion({required bool activa}) {
    _conSesion = activa;
    if (activa) _informar();
  }

  void _alTocar(String envioId) {
    // Lo que trae un aviso no es confiable: solo un identificador va a la ruta.
    if (!_id.hasMatch(envioId) || !_vistos.add(envioId)) return;
    _pendientes.add(envioId);
    if (_conSesion) _informar();
  }

  void _informar() {
    final ahora = List.of(_pendientes);
    _pendientes.clear();
    for (final id in ahora) {
      unawaited(_uno(id));
    }
  }

  Future<void> _uno(String id) async {
    try {
      await DefaultApi(dio()).registrarToqueDeCampanaPush(envioId: id);
    } catch (_) {
      // No se cuenta.
    }
  }

  Future<void> detener() async {
    await _suscripcion?.cancel();
    _suscripcion = null;
  }
}
