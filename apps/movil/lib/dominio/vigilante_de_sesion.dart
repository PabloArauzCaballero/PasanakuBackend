import 'package:flutter/widgets.dart' show AppLifecycleState;

/// Tiempo máximo que la app puede quedar fuera antes de pedir desbloqueo.
const salidaCorta = Duration(seconds: 60);

/// Inactividad máxima con la app abierta.
const inactividadMaxima = Duration(minutes: 5);

/// Frecuencia de revisión de inactividad en primer plano.
const revisionDeInactividad = Duration(seconds: 15);

enum MotivoDeBloqueo { arranque, segundoPlano, inactividad }

/// Regla pura del bloqueo local; las dependencias externas se inyectan.
class Vigilante {
  Vigilante({
    required this.ahora,
    required this.bloquear,
    required this.bloqueada,
    bool Function()? haySesion,
  }) : _haySesion = haySesion ?? _siempre,
       _ultimaInteraccion = ahora();

  final DateTime Function() ahora;
  final void Function(MotivoDeBloqueo) bloquear;
  final bool Function() bloqueada;

  /// El candado cuida una cuenta abierta. Sin sesión —el alta, la portada, el
  /// login— no hay nada que cuidar, y bloquear ahí dejaba a la persona frente a un
  /// candado que nadie podía levantar: «Ingresar de nuevo» cierra la sesión, y una
  /// sesión anónima no tiene nada que cerrar (alta trabada al volver, 2026-12-03).
  final bool Function() _haySesion;

  static bool _siempre() => true;

  void _bloquearSiHaySesion(MotivoDeBloqueo motivo) {
    if (_haySesion()) bloquear(motivo);
  }

  DateTime? _salidaEn;
  DateTime _ultimaInteraccion;

  bool _inactivaDemasiado(DateTime instante) {
    final inactividad = instante.difference(_ultimaInteraccion);
    // Si el reloj retrocede, no es seguro asumir que la sesión siga desbloqueada.
    return inactividad.isNegative || inactividad >= inactividadMaxima;
  }

  void cambioDeEstado(AppLifecycleState estado) {
    final instante = ahora();
    switch (estado) {
      case AppLifecycleState.hidden:
      case AppLifecycleState.paused:
        // Avisos repetidos al salir no deben reiniciar la ventana corta.
        _salidaEn ??= instante;
        return;
      case AppLifecycleState.inactive:
      case AppLifecycleState.detached:
        // Inactive también se emite por biometría/centro de control; detached no equivale a salida.
        return;
      case AppLifecycleState.resumed:
        final salida = _salidaEn;
        _salidaEn = null;
        if (bloqueada()) return;
        if (salida != null) {
          final fuera = instante.difference(salida);
          if (fuera.isNegative || fuera > salidaCorta) {
            _bloquearSiHaySesion(MotivoDeBloqueo.segundoPlano);
            return;
          }
        }
        if (_inactivaDemasiado(instante)) {
          _bloquearSiHaySesion(MotivoDeBloqueo.inactividad);
        }
    }
  }

  void interaccion() => _ultimaInteraccion = ahora();

  void revisar() {
    if (_salidaEn != null || bloqueada()) return;
    if (_inactivaDemasiado(ahora())) {
      _bloquearSiHaySesion(MotivoDeBloqueo.inactividad);
    }
  }

  void desbloqueado() => _ultimaInteraccion = ahora();
}
