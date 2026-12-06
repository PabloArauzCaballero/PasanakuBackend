import 'dart:async';
import 'dart:typed_data';

import 'package:aportaya_movil/dominio/cierre_de_sesion.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _Transporte implements HttpClientAdapter {
  final llamadas = <String>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    llamadas.add('${options.method} ${options.uri.path}');
    return ResponseBody.fromString('', 204);
  }

  @override
  void close({bool force = false}) {}
}

/// El cierre de sesión da de baja el canal push con el acceso VIGENTE y, pase lo que
/// pase con esa baja, la sesión local se cierra (DOBLE declarado de la baja).
void main() {
  Future<(Sesion, CierreDeSesion, _Transporte)> armar(
    BajaDelCanalPush baja,
  ) async {
    final sesion = Sesion(AlmacenEnMemoria());
    await sesion.abrir(acceso: 'acceso-sintetico', refresco: 'refresco');
    final transporte = _Transporte();
    final dio = Dio(BaseOptions(baseUrl: 'https://api.pruebas.test/api/v1'))
      ..httpClientAdapter = transporte;
    return (sesion, CierreDeSesion(sesion, dio, baja), transporte);
  }

  test(
    'correcto: da de baja el canal con el acceso vigente y cierra la sesión',
    () async {
      String? acceso;
      final (sesion, cierre, _) = await armar((a) async {
        acceso = a;
        return true;
      });

      await cierre.ejecutar();

      expect(acceso, 'acceso-sintetico');
      expect(sesion.estado, EstadoDeSesion.anonima);
      sesion.dispose();
    },
  );

  test('límite: si la baja lanza, la sesión se cierra igual', () async {
    final (sesion, cierre, _) = await armar((_) async => throw StateError('x'));

    await cierre.ejecutar();

    expect(sesion.estado, EstadoDeSesion.anonima);
    sesion.dispose();
  });

  test(
    'inválido: si la baja se cuelga, el cierre local no espera más que su plazo',
    () async {
      final (sesion, cierre, _) = await armar((_) => Completer<bool>().future);

      await cierre.ejecutar().timeout(const Duration(seconds: 6));

      expect(sesion.estado, EstadoDeSesion.anonima);
      sesion.dispose();
    },
  );

  test(
    'sin baja configurada (web) el cierre sigue siendo el de siempre',
    () async {
      final sesion = Sesion(AlmacenEnMemoria());
      await sesion.abrir(acceso: 'a', refresco: 'r');
      final dio = Dio(BaseOptions(baseUrl: 'https://api.pruebas.test/api/v1'))
        ..httpClientAdapter = _Transporte();
      await CierreDeSesion(sesion, dio).ejecutar();
      expect(sesion.estado, EstadoDeSesion.anonima);
      sesion.dispose();
    },
  );
}
