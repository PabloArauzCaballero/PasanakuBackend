import 'dart:convert';

import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/verificacion_contrato.dart';
import 'package:aportaya_movil/pantallas/soporte/capa_de_aviso_de_contrato.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// Doble del gateway: contesta `/version` con el cuerpo dado.
class _Gateway implements HttpClientAdapter {
  _Gateway(this.cuerpo);
  final Map<String, Object?> cuerpo;

  @override
  Future<ResponseBody> fetch(RequestOptions options, _, _) async =>
      ResponseBody.fromString(
        jsonEncode(cuerpo),
        200,
        headers: {
          Headers.contentTypeHeader: [Headers.jsonContentType],
        },
      );

  @override
  void close({bool force = false}) {}
}

Future<void> _montar(WidgetTester tester, Map<String, Object?> cuerpo) async {
  final dio = Dio(BaseOptions(baseUrl: 'http://gateway.test'))
    ..httpClientAdapter = _Gateway(cuerpo);
  await tester.pumpWidget(
    ProviderScope(
      overrides: [dioProvider.overrideWithValue(dio)],
      child: const MaterialApp(
        home: CapaDeAvisoDeContrato(child: Text('contenido')),
      ),
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  final aviso = find.textContaining('Hay una versión nueva de AportaYa');

  testWidgets(
    'el gateway pide otro contrato: avisa y deja seguir usando la app',
    (tester) async {
      await _montar(tester, {'servicio': 'gateway', 'contrato': 'otro'});
      expect(aviso, findsOneWidget);
      expect(find.text('contenido'), findsOneWidget);
    },
  );

  testWidgets('el mismo contrato, o un gateway que no lo dice: sin aviso', (
    tester,
  ) async {
    await _montar(tester, {'contrato': versionDeContratoCompilada});
    expect(aviso, findsNothing);
    await tester.pumpWidget(const SizedBox());
    await _montar(tester, {'servicio': 'gateway', 'estado': 'en linea'});
    expect(aviso, findsNothing);
  });
}
