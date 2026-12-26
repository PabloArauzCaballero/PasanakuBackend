import 'dart:convert';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/puertos/almacen_seguro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/consultar_puntaje.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

const _yo = 'e8400000-0000-4000-8000-000000000001';

class _EnMemoria implements AlmacenSeguro {
  final _datos = <String, String>{};
  @override
  Future<String?> leer(String clave) async => _datos[clave];
  @override
  Future<void> guardar(String clave, String valor) async =>
      _datos[clave] = valor;
  @override
  Future<void> borrar(String clave) async => _datos.remove(clave);
}

/// Encontrado el 2026-12-25: un aviso abre «Mi puntaje» sin decir de quién, y la app pedía
/// `/reputacion//puntaje` (404, «No encontramos lo que buscabas»).
void main() {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');

  for (final (caso, pedido) in [
    ('correcto: con el id en la ruta', _yo),
    ('límite: sin id, como llega desde un aviso', ''),
  ]) {
    test('$caso, pide el puntaje de la persona de la sesión', () async {
      final sesion = Sesion(_EnMemoria());
      addTearDown(sesion.dispose);
      await sesion.abrir(
        acceso:
            '${parte({'alg': 'none'})}.${parte({'sub': _yo, 'permisos': <String>[]})}.',
      );
      final rutas = <String>[];
      final dio = Dio(BaseOptions(baseUrl: 'http://doble.invalid'))
        ..interceptors.add(
          InterceptorsWrapper(
            onRequest: (o, h) {
              rutas.add(o.path);
              h.reject(DioException(requestOptions: o));
            },
          ),
        );
      final c = ProviderContainer(
        retry: (_, _) => null,
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          dioProvider.overrideWithValue(dio),
        ],
      );
      addTearDown(c.dispose);
      final s = c.listen(puntajeProvider(pedido), (_, _) {});
      addTearDown(s.close);
      await expectLater(
        c.read(puntajeProvider(pedido).future),
        throwsA(anything),
      );
      expect(rutas, ['/reputacion/$_yo/puntaje']);
    });
  }
}
