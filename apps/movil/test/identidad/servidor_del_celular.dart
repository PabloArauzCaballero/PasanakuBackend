import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

const destinoDelCelular = '+591 ******00';

/// Doble declarado (regla 65) de las rutas del código del celular de `identidad.yaml`.
class ServidorDelCelular implements HttpClientAdapter {
  /// Lo que contesta `/canales`; `null` es que no responde.
  List<String>? canales = ['CORREO', 'WHATSAPP'];

  /// Código de error del próximo pedido o confirmación; `null` es éxito.
  String? fallaAlPedir;
  String? fallaAlConfirmar;
  int envios = 0;
  String venceEn = '2030-01-01T00:00:00Z';
  Map<String, dynamic>? alta;
  final claves = <String>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? cuerpo,
    Future<void>? cancelar,
  ) async {
    final ruta = o.uri.path;
    if (ruta.endsWith('/verificaciones/canales')) {
      if (canales == null) {
        throw DioException.connectionError(requestOptions: o, reason: 'caído');
      }
      return _responder(200, {'canales': canales});
    }
    if (ruta.endsWith('/confirmacion')) {
      return fallaAlConfirmar == null
          ? _responder(200, {'verificada': true})
          : _error(fallaAlConfirmar!);
    }
    if (ruta.endsWith('/verificaciones/correo')) {
      envios++;
      return _responder(202, {
        'verificacionId': '44444444-4444-4444-8444-444444444444',
        'destinoEnmascarado': 'ro***@example.com',
        'expiraEn': venceEn,
      });
    }
    if (ruta.endsWith('/verificaciones/telefono')) {
      envios++;
      claves.add('${o.headers['Idempotency-Key']}');
      return fallaAlPedir == null
          ? _responder(202, {
              'verificacionId': '33333333-3333-4333-8333-333333333333',
              'destinoEnmascarado': destinoDelCelular,
              'expiraEn': venceEn,
              'reenviarEnSegundos': 60,
            })
          : _error(fallaAlPedir!);
    }
    return _responder(404, {'codigo': 'AP-NO-ESTA', 'mensaje': 'no está'});
  }

  ResponseBody _error(String codigo) =>
      _responder(422, {'codigo': codigo, 'mensaje': 'x', 'trazaId': 't-1'});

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
