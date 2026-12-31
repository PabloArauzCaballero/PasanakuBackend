import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';

const destinoDeMentira = 'pe***@example.invalid';

typedef Falla = ({int estado, String? codigo, String? desde});

/// Doble declarado (regla 65) del `POST /usuarios/verificaciones/correo` de `identidad.yaml`.
/// Contesta lo que diga [falla]; `null` es el 202 de siempre.
class ServidorDelCodigo implements HttpClientAdapter {
  Falla? falla;
  bool sinRed = false;
  int pedidos = 0;

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? cuerpo,
    Future<void>? cancelar,
  ) async {
    pedidos++;
    if (sinRed) {
      throw DioException.connectionError(requestOptions: o, reason: 'sin red');
    }
    final f = falla;
    return ResponseBody.fromString(
      jsonEncode(
        f == null
            ? {
                'verificacionId': 'dddddddd-0000-4000-8000-0000000000b1',
                'destinoEnmascarado': destinoDeMentira,
                'expiraEn': '2099-01-01T00:00:00Z',
              }
            : {
                if (f.codigo != null) 'codigo': f.codigo,
                'trazaId': 't-alta',
                if (f.desde != null) 'detalle': {'desde': f.desde},
              },
      ),
      f?.estado ?? 202,
      headers: {
        Headers.contentTypeHeader: [Headers.jsonContentType],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}
