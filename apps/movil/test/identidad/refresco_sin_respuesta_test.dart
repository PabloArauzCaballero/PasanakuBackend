import 'dart:convert';
import 'dart:typed_data';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// R-B-01 (REV-B del #590): Pablo vio «no podés continuar porque tu sesión se
/// cerró». Ese aviso solo sale con la sesión ACTIVA cuando el refresco falla
/// (`cliente.dart`). Durante la verificación de identidad desde adentro de la app
/// (cámara, subida de cinco fotos, volver de segundo plano) el acceso de 15 min
/// vence y el refresco puede no llegar nunca al servidor: red del celular cortada,
/// app suspendida, o el `Dio` del refresco sin plazo. Antes, CUALQUIER fallo del
/// refresco —también uno sin respuesta— cerraba la sesión con motivo `cerrada`.
///
/// Doble del servidor (regla 65), tres niveles del contrato `POST /sesion/refrescar`:
/// correcto (rota y la petición se reintenta), límite (sin respuesta: la sesión NO
/// se cierra y el error es de red), inválido (el servidor rechaza con 401: se cierra
/// como siempre).
enum _Refresco { rota, sinRespuesta, rechaza, conEstado }

class _Servidor implements HttpClientAdapter {
  _Servidor(this.modo, [this.estado = 0, this.codigo = 'AP-GW-500']);
  final _Refresco modo;
  final int estado;
  final String codigo;
  var refrescos = 0;

  @override
  Future<ResponseBody> fetch(
    RequestOptions o,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    if (o.path == '/sesion/refrescar') {
      refrescos++;
      switch (modo) {
        case _Refresco.rota:
          return _json(200, {'acceso': 'nuevo', 'refresco': 'r2'});
        case _Refresco.sinRespuesta:
          throw DioException(
            requestOptions: o,
            type: DioExceptionType.connectionError,
            message: 'sin red',
          );
        case _Refresco.rechaza:
          return _json(401, {'codigo': 'AP-CU04-08', 'trazaId': 't'});
        case _Refresco.conEstado:
          return _json(estado, {'codigo': codigo, 'trazaId': 't'});
      }
    }
    final auth = o.headers['Authorization'];
    if (auth == 'Bearer nuevo') return _json(201, {'ok': true});
    return _json(401, {'codigo': 'AP-AUTH-01', 'trazaId': 't'});
  }

  ResponseBody _json(int estado, Map<String, Object> cuerpo) =>
      ResponseBody.fromBytes(
        utf8.encode(jsonEncode(cuerpo)),
        estado,
        headers: {
          Headers.contentTypeHeader: [Headers.jsonContentType],
        },
      );

  @override
  void close({bool force = false}) {}
}

Future<(Sesion, Dio, _Servidor)> _armar(
  _Refresco modo, [
  int estado = 0,
  String codigo = 'AP-GW-500',
]) async {
  final sesion = Sesion(AlmacenEnMemoria(), () => DateTime.utc(2026, 12, 4));
  await sesion.abrir(acceso: 'vencido', refresco: 'r1');
  final dio = Dio(BaseOptions(baseUrl: 'https://pruebas.aportaya.bo/api/v1'));
  final servidor = _Servidor(modo, estado, codigo);
  dio.httpClientAdapter = servidor;
  instalarInterceptores(dio, sesion);
  return (sesion, dio, servidor);
}

void main() {
  const subida = '/usuarios/u-1/documentos';

  test(
    'correcto: el acceso vencido se renueva y la subida se reintenta',
    () async {
      final (sesion, dio, servidor) = await _armar(_Refresco.rota);

      final r = await dio.post<Map<String, dynamic>>(subida, data: {});

      expect(r.statusCode, 201);
      expect(servidor.refrescos, 1);
      expect(sesion.activa, isTrue);
    },
  );

  test('límite: si el refresco no llega al servidor, la sesión NO se cierra y '
      'la pantalla recibe un error de red (reintentable)', () async {
    final (sesion, dio, _) = await _armar(_Refresco.sinRespuesta);

    final error = await dio
        .post<Map<String, dynamic>>(subida, data: {})
        .then<Object?>((_) => null, onError: (Object e) => e);

    expect(sesion.activa, isTrue, reason: 'no hubo rechazo del servidor');
    expect(sesion.tomarMotivoDeSalida(), isNull);
    expect(errorDeDominio(error!), isA<ErrorDeRed>());
  });

  test('inválido: si el servidor rechaza el refresco, la sesión se cierra con '
      'motivo cerrada, como siempre', () async {
    final (sesion, dio, _) = await _armar(_Refresco.rechaza);

    await expectLater(
      dio.post<Map<String, dynamic>>(subida, data: {}),
      throwsA(isA<DioException>()),
    );

    expect(sesion.activa, isFalse);
    expect(sesion.tomarMotivoDeSalida(), MotivoDeSalida.cerrada);
  });

  // R-B-11 (pasada 2 de REV-B): un 429 o un 5xx del gateway (Kong) al refrescar
  // son transitorios, no un rechazo: la sesión sigue y el error es reintentable.
  for (final estado in [429, 500, 502, 503, 504]) {
    test(
      'límite: el refresco responde $estado → la sesión NO se cierra',
      () async {
        final (sesion, dio, _) = await _armar(_Refresco.conEstado, estado);

        final error = await dio
            .post<Map<String, dynamic>>(subida, data: {})
            .then<Object?>((_) => null, onError: (Object e) => e);

        expect(sesion.activa, isTrue);
        expect(sesion.tomarMotivoDeSalida(), isNull);
        expect(errorDeDominio(error!), isA<ErrorDeRed>());
      },
    );
  }

  // Solo un rechazo explícito cierra: 401, 403 o el código AP-CU04-08.
  for (final (estado, codigo) in [
    (401, 'AP-SES-01'),
    (403, 'AP-SES-02'),
    (422, 'AP-CU04-08'),
  ]) {
    test(
      'inválido: el refresco responde $estado $codigo → la sesión se cierra',
      () async {
        final (sesion, dio, _) = await _armar(
          _Refresco.conEstado,
          estado,
          codigo,
        );

        await expectLater(
          dio.post<Map<String, dynamic>>(subida, data: {}),
          throwsA(isA<DioException>()),
        );

        expect(sesion.activa, isFalse);
        expect(sesion.tomarMotivoDeSalida(), MotivoDeSalida.cerrada);
      },
    );
  }
}
