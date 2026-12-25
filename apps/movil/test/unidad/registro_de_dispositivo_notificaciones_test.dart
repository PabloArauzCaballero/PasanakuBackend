import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:aportaya_movil/dominio/puertos/registro_de_dispositivo.dart';
import 'package:aportaya_movil/infraestructura/registro_de_dispositivo_notificaciones.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

/// DOBLE declarado del transporte (regla 65): contesta lo que se le pide y anota lo que
/// salió. No prueba el backend real; el contrato lo cubre la prueba del servicio.
/// Los tokens son sintéticos.
class _Transporte implements HttpClientAdapter {
  _Transporte(this.responder);

  final FutureOr<ResponseBody> Function(RequestOptions) responder;
  final pedidos = <RequestOptions>[];
  final cuerpos = <String>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    pedidos.add(options);
    if (requestStream != null) {
      final bytes = <int>[];
      await for (final trozo in requestStream) {
        bytes.addAll(trozo);
      }
      cuerpos.add(utf8.decode(bytes));
    }
    return responder(options);
  }

  @override
  void close({bool force = false}) {}
}

ResponseBody _json(int estado, String cuerpo) => ResponseBody.fromString(
  cuerpo,
  estado,
  headers: {
    Headers.contentTypeHeader: ['application/json'],
  },
);

const _ok =
    '{"id":"11111111-1111-4111-8111-111111111111","plataforma":"ANDROID","estado":"ACTIVO"}';
const _error = '{"codigo":"AP-CU80-06","mensaje":"no valido","trazaId":"t-1"}';
const _token = 'token-sintetico-de-prueba-registro-1';

(RegistroDeDispositivoNotificaciones, _Transporte) _armar(
  FutureOr<ResponseBody> Function(RequestOptions) responder,
) {
  final transporte = _Transporte(responder);
  final dio = Dio(BaseOptions(baseUrl: 'https://api.pruebas.test/api/v1'))
    ..httpClientAdapter = transporte;
  return (RegistroDeDispositivoNotificaciones(() => dio), transporte);
}

void main() {
  group('registrar', () {
    test(
      'correcto: PUT al canal-push con el token en el CUERPO, plataforma codificada y sin token en la URL',
      () async {
        final (registro, transporte) = _armar((_) => _json(200, _ok));

        final r = await registro.registrar(
          token: _token,
          plataforma: 'android',
        );

        expect(r, ResultadoDeRegistro.registrado);
        final pedido = transporte.pedidos.single;
        expect(pedido.method, 'PUT');
        expect(pedido.uri.path, '/api/v1/notificaciones/canal-push');
        expect(pedido.uri.toString(), isNot(contains(_token)));
        final cuerpo = jsonDecode(transporte.cuerpos.single) as Map;
        expect(cuerpo, {'token': _token, 'plataforma': 'ANDROID'});
      },
    );

    test('correcto: iOS viaja como IOS', () async {
      final (registro, transporte) = _armar((_) => _json(200, _ok));
      await registro.registrar(token: _token, plataforma: 'ios');
      final cuerpo = jsonDecode(transporte.cuerpos.single) as Map;
      expect(cuerpo['plataforma'], 'IOS');
    });

    test(
      'límite: un token de 255 caracteres (el tope del contrato) sale entero',
      () async {
        final largo = 'x' * 255;
        final (registro, transporte) = _armar((_) => _json(200, _ok));

        final r = await registro.registrar(token: largo, plataforma: 'android');

        expect(r, ResultadoDeRegistro.registrado);
        expect((jsonDecode(transporte.cuerpos.single) as Map)['token'], largo);
      },
    );

    test(
      'inválido: una plataforma desconocida no sale a la red y es rechazado',
      () async {
        final (registro, transporte) = _armar((_) => _json(200, _ok));

        final r = await registro.registrar(token: _token, plataforma: 'web');

        expect(r, ResultadoDeRegistro.rechazado);
        expect(transporte.pedidos, isEmpty);
      },
    );

    for (final estado in [400, 401, 403, 422]) {
      test(
        'inválido: $estado del backend es rechazado (reintentar no sirve)',
        () async {
          final (registro, _) = _armar((_) => _json(estado, _error));
          expect(
            await registro.registrar(token: _token, plataforma: 'android'),
            ResultadoDeRegistro.rechazado,
          );
        },
      );
    }

    for (final estado in [408, 429, 500, 502, 503]) {
      test(
        'inválido: $estado es falla transitoria (se reintenta después)',
        () async {
          final (registro, _) = _armar((_) => _json(estado, _error));
          expect(
            await registro.registrar(token: _token, plataforma: 'android'),
            ResultadoDeRegistro.fallaTransitoria,
          );
        },
      );
    }

    test('inválido: sin red es falla transitoria y NO lanza', () async {
      final (registro, _) = _armar(
        (o) => throw DioException.connectionError(
          requestOptions: o,
          reason: 'sin red',
        ),
      );
      expect(
        await registro.registrar(token: _token, plataforma: 'android'),
        ResultadoDeRegistro.fallaTransitoria,
      );
    });

    test(
      'inválido: una respuesta ilegible no rompe la app (falla transitoria)',
      () async {
        final (registro, _) = _armar((_) => _json(200, 'esto no es json'));
        expect(
          await registro.registrar(token: _token, plataforma: 'android'),
          ResultadoDeRegistro.fallaTransitoria,
        );
      },
    );

    test('el token no aparece en nada que el adaptador devuelva', () async {
      final (registro, _) = _armar((_) => _json(422, _error));
      final r = await registro.registrar(token: _token, plataforma: 'android');
      expect(r.toString(), isNot(contains(_token)));
    });
  });

  group('darDeBaja', () {
    test('correcto: DELETE al canal-push con el acceso y sin cuerpo', () async {
      final (registro, transporte) = _armar(
        (_) => ResponseBody.fromString('', 204),
      );

      final ok = await registro.darDeBaja(
        headers: {'Authorization': 'Bearer acceso-sintetico'},
      );

      expect(ok, isTrue);
      final pedido = transporte.pedidos.single;
      expect(pedido.method, 'DELETE');
      expect(pedido.uri.path, '/api/v1/notificaciones/canal-push');
      expect(pedido.headers['Authorization'], 'Bearer acceso-sintetico');
    });

    test('inválido: 401, 500 o sin red devuelven false y no lanzan', () async {
      for (final responder in <FutureOr<ResponseBody> Function(RequestOptions)>[
        (_) => _json(401, _error),
        (_) => _json(500, _error),
        (o) =>
            throw DioException.connectionError(requestOptions: o, reason: 'x'),
      ]) {
        final (registro, _) = _armar(responder);
        expect(await registro.darDeBaja(), isFalse);
      }
    });
  });
}
