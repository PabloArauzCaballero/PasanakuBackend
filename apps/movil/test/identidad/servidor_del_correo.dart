import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

const destinoDelCorreo = 'ro***@example.com';

/// Doble declarado (regla 65) del correo de la cuenta en `identidad.yaml`.
class ServidorDelCorreo implements HttpClientAdapter {
  /// El correo que ya tiene la cuenta; `null` es sin correo.
  String? correo;

  /// Código de error del próximo pedido o confirmación; `null` es éxito.
  String? fallaAlPedir;
  String? fallaAlConfirmar;
  bool fallaElPerfil = false;
  final pedidos = <Map<String, dynamic>>[];
  final claves = <Object?>[];

  /// Mientras no se complete, ningún pedido ni confirmación contesta.
  Completer<void>? retener;

  /// El pedido del código se corta sin respuesta: la app no sabe si llegó.
  bool sinRespuesta = false;

  /// Estado con que responde [fallaAlPedir].
  int estadoDeLaFalla = 422;

  /// El pedido del código contesta 202 sin cuerpo.
  bool sinCuerpo = false;

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? cuerpo,
    Future<void>? cancelar,
  ) async {
    final ruta = o.uri.path;
    if (!ruta.endsWith('/usuarios/yo/perfil')) await retener?.future;
    if (ruta.endsWith('/usuarios/yo/perfil')) {
      return fallaElPerfil
          ? _error('AP-CU07-00', 503)
          : _responder(200, {'correo': correo});
    }
    if (ruta.endsWith('/usuarios/yo/correo/codigo')) {
      pedidos.add(_enviado(o));
      claves.add(o.headers['Idempotency-Key']);
      if (sinRespuesta) {
        throw DioException.connectionError(
          requestOptions: o,
          reason: 'sin red',
        );
      }
      if (sinCuerpo) {
        return ResponseBody.fromString(
          '',
          202,
          headers: {
            Headers.contentTypeHeader: [Headers.jsonContentType],
          },
        );
      }
      return fallaAlPedir == null
          ? _responder(202, {
              'verificacionId': '55555555-5555-4555-8555-555555555555',
              'destinoEnmascarado': destinoDelCorreo,
              'expiraEn': '2030-01-01T00:00:00Z',
            })
          : _error(fallaAlPedir!, estadoDeLaFalla);
    }
    if (ruta.endsWith('/usuarios/yo/correo/confirmacion')) {
      if (fallaAlConfirmar != null) return _error(fallaAlConfirmar!, 422);
      correo = _enviado(o)['correo'] as String?;
      return _responder(200, {'destinoEnmascarado': destinoDelCorreo});
    }
    return _responder(404, {'codigo': 'AP-NO-ESTA', 'mensaje': 'no está'});
  }

  /// El cliente generado manda el cuerpo ya serializado.
  Map<String, dynamic> _enviado(RequestOptions o) =>
      (o.data is String ? jsonDecode(o.data as String) : o.data)
          as Map<String, dynamic>;

  ResponseBody _error(String codigo, int estado) =>
      _responder(estado, {'codigo': codigo, 'mensaje': 'x', 'trazaId': 't-1'});

  ResponseBody _responder(int estado, Object cuerpo) => ResponseBody.fromString(
    jsonEncode(cuerpo),
    estado,
    headers: {
      Headers.contentTypeHeader: [Headers.jsonContentType],
    },
  );

  @override
  void close({bool force = false}) {}
}
