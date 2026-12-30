import 'dart:async';
import 'dart:math';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../dominio/errores.dart' show ErrorDeApi;
import '../dominio/rechazos_definitivos.dart';
import 'sesion.dart';

typedef Intentos = Map<String, ({String huella, String clave})>;

/// Una clave de idempotencia por **intento de negocio** (F1.L6.M12).
///
/// - El intento es el formulario más su **contenido normalizado** (importe, destino…):
///   reenviar lo mismo (doble toque, mala señal, timeout) reusa la clave y el
///   servidor no duplica; corregir el importe es otro intento y lleva otra clave.
/// - Ante un **rechazo definitivo** (un código que el contrato define) la clave se libera: el
///   servidor no hizo nada y la persona tiene que poder corregir y reenviar.
/// - Ante la **duda** (todo lo demás: timeout, 5xx, 409, un código desconocido) la clave se conserva: si el
///   servidor alcanzó a procesar, el reintento con la misma clave no duplica.
/// - Ante el éxito se cierra: la próxima vez es otra operación.
/// - Las claves son de una persona: si en el mismo teléfono entra otra, no las hereda, y
///   quien las pidió las retoma al volver. Sin sesión no se cambia de dueño.
class Idempotencia extends Notifier<Intentos> {
  String? _dueno;
  final _deOtros = <String, Intentos>{};

  @override
  Intentos build() => {};

  void _deQuienEsta() {
    final actual = ref.read(sesionProvider).usuarioIdActual;
    if (actual == null || actual == _dueno) return;
    final anterior = _dueno;
    _dueno = actual;
    // Lo pedido antes de que hubiera dueño (el alta) queda para quien entra.
    if (anterior == null) return;
    _deOtros[anterior] = state;
    state = _deOtros.remove(actual) ?? {};
  }

  String claveDe(String formularioId, {String contenido = ''}) {
    _deQuienEsta();
    final existente = state[formularioId];
    if (existente != null && existente.huella == contenido) {
      return existente.clave;
    }
    final nueva = _uuidV4();
    state = {...state, formularioId: (huella: contenido, clave: nueva)};
    return nueva;
  }

  /// Vuelve a usar una clave que sobrevivió a un cierre de la app: el servidor
  /// reconoce la misma operación y no la repite.
  void restaurar(String formularioId, String clave, {String contenido = ''}) {
    _deQuienEsta();
    state = {...state, formularioId: (huella: contenido, clave: clave)};
  }

  /// Solo cuando el efecto se confirmó, o cuando el servidor lo rechazó sin efecto.
  /// Con [clave], solo si sigue siendo esa: una respuesta que llega tarde no cierra un intento posterior.
  void cerrar(String formularioId, {String? clave}) {
    _deQuienEsta();
    if (clave != null && state[formularioId]?.clave != clave) {
      for (final intentos in _deOtros.values) {
        if (intentos[formularioId]?.clave == clave) {
          intentos.remove(formularioId);
        }
      }
      return;
    }
    state = {...state}..remove(formularioId);
  }

  /// Para llamar desde un `onDispose`, donde Riverpod no deja cambiar otro proveedor: cierra apenas termina.
  void cerrarAlSalir(String formularioId) => unawaited(
    Future.microtask(() {
      if (ref.mounted) cerrar(formularioId);
    }),
  );

  /// Después de un fallo: libera la clave si el rechazo es definitivo, la conserva si
  /// el resultado es desconocido.
  void trasElFallo(String formularioId, Object error) {
    if (esRechazoDefinitivo(error)) cerrar(formularioId);
  }

  /// Lo mismo para el desafío del segundo factor, que tiene su propia clave.
  void trasElDesafio(String formularioId, Object error) {
    if (esRechazoDefinitivo(error) || _rechazadoCon(error, codigosDelDesafio)) {
      cerrar(formularioId);
    }
  }
}

/// `true` solo si el servidor dijo, con un código que el contrato define, que **no lo hizo**
/// ([codigosDeRechazoDefinitivo]). Un código desconocido, un error sin código, un conflicto, una
/// sesión vencida, un 5xx o la falta de respuesta dejan el resultado en duda.
bool esRechazoDefinitivo(Object error) =>
    _rechazadoCon(error, codigosDeRechazoDefinitivo);

bool _rechazadoCon(Object error, Set<String> codigos) {
  final r = respuestaDelRechazo(error);
  return r != null &&
      r.estado >= 400 &&
      r.estado < 500 &&
      !const {401, 403, 408, 425, 429}.contains(r.estado) &&
      codigos.contains(r.codigo);
}

/// El estado y el código con que respondió el servidor, venga el error crudo de la red o ya
/// traducido; `null` si no hubo respuesta.
({int estado, String? codigo})? respuestaDelRechazo(Object error) {
  if (error is ErrorDeApi) return (estado: error.estado, codigo: error.codigo);
  if (error is! DioException) return null;
  final r = error.response;
  final estado = r?.statusCode;
  if (estado == null) return null;
  final cuerpo = r!.data;
  final codigo = switch (cuerpo) {
    {'codigo': final String c} => c,
    _ => error.error is ErrorDeApi ? (error.error! as ErrorDeApi).codigo : null,
  };
  return (estado: estado, codigo: codigo);
}

final idempotenciaProvider = NotifierProvider<Idempotencia, Intentos>(
  Idempotencia.new,
);

String _uuidV4() {
  final r = Random.secure();
  final b = List<int>.generate(16, (_) => r.nextInt(256));
  b[6] = (b[6] & 0x0f) | 0x40;
  b[8] = (b[8] & 0x3f) | 0x80;
  final h = b.map((x) => x.toRadixString(16).padLeft(2, '0')).join();
  return '${h.substring(0, 8)}-${h.substring(8, 12)}-${h.substring(12, 16)}-${h.substring(16, 20)}-${h.substring(20)}';
}
