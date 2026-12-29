import 'dart:async';
import 'dart:convert';
import 'dart:math';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_invitar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// DOBLE declarado de `grupos` (regla 65) para invitar a un número y anular: contesta en orden lo
/// que dicen [alInvitar] y [alAnular]. `null` es éxito; `(0, '')` es que no hubo respuesta.
class ServidorDeInvitaciones extends Interceptor {
  ServidorDeInvitaciones({
    this.alInvitar = const [null],
    this.alAnular = const [null],
    this.vivas = const [],
    this.alListar = const [null],
  });

  final List<(int, String)?> alInvitar;
  final List<(int, String)?> alAnular;

  /// Lo que devuelve la lista de invitaciones sin usar; las anuladas dejan de figurar.
  final List<Map<String, Object?>> vivas;

  /// En orden; el último se repite.
  final List<(int, String)?> alListar;
  var listados = 0;
  final telefonos = <String>[];
  final claves = <String>[];
  final anuladas = <String>[];

  /// Si está, la respuesta de invitar espera a que se complete.
  Completer<void>? espera;

  static const grupo = '11111111-1111-4111-8111-111111111111';
  static String id(int n) => '22222222-2222-4222-8222-22222222222$n';

  @override
  Future<void> onRequest(
    RequestOptions options,
    RequestInterceptorHandler handler,
  ) async {
    if (options.path.endsWith('/revocacion')) {
      final r = alAnular[anuladas.length];
      anuladas.add('${options.method} ${options.path}');
      return _contestar(options, handler, r, 204, null);
    }
    if (!options.path.endsWith('/invitaciones')) return handler.next(options);
    if (options.method == 'GET') {
      final r = alListar[min(listados++, alListar.length - 1)];
      return _contestar(options, handler, r, 200, {
        'invitaciones': [
          for (final viva in vivas)
            if (!anuladas.any((a) => a.contains('${viva['invitacionId']}')))
              viva,
        ],
      });
    }
    final r = alInvitar[telefonos.length];
    final cuerpo = jsonDecode(options.data as String) as Map;
    telefonos.add(cuerpo['telefonoInvitado'] as String);
    claves.add(options.headers['Idempotency-Key'] as String);
    final numero = telefonos.length;
    if (espera case final e?) await e.future;
    _contestar(options, handler, r, 201, {
      'invitacionId': id(numero),
      'mensaje': 'x',
      'enlace':
          'aportaya://unirse/11111111-1111-4111-8111-111111111111.${'a' * 64}',
      'expiraEn': '2026-10-13T15:30:00Z',
    });
  }

  void _contestar(
    RequestOptions options,
    RequestInterceptorHandler handler,
    (int, String)? rechazo,
    int exito,
    Object? cuerpo,
  ) {
    if (rechazo == null) {
      return handler.resolve(
        Response(requestOptions: options, statusCode: exito, data: cuerpo),
      );
    }
    final (estado, codigo) = rechazo;
    if (estado == 0) {
      return handler.reject(
        DioException.receiveTimeout(
          timeout: Duration.zero,
          requestOptions: options,
        ),
        true,
      );
    }
    handler.reject(
      DioException.badResponse(
        statusCode: estado,
        requestOptions: options,
        response: Response(
          requestOptions: options,
          statusCode: estado,
          data: {'codigo': codigo, 'trazaId': 't-1'},
        ),
      ),
      true, // que pase por la traducción de errores de la app
    );
  }
}

Future<void> montarInvitar(
  WidgetTester tester,
  ServidorDeInvitaciones servidor,
) async {
  tester.view.physicalSize = const Size(400, 1800);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, adaptador: _) = dioSimulado();
  dio.interceptors.add(servidor);
  await tester.pumpWidget(
    ProviderScope(
      retry: (r, e) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: Builder(
          builder: (context) => TextButton(
            onPressed: () => Navigator.of(context).push(
              MaterialPageRoute<void>(
                builder: (_) => const PantallaInvitar(
                  grupoId: ServidorDeInvitaciones.grupo,
                ),
              ),
            ),
            child: const Text('ABRIR'),
          ),
        ),
      ),
    ),
  );
  await tocar(tester, 'ABRIR');
}

Future<void> tocar(WidgetTester tester, String texto) async {
  await tester.ensureVisible(find.text(texto).last);
  await tester.tap(find.text(texto).last);
  await tester.pumpAndSettle();
}

Future<void> invitarA(WidgetTester tester, String digitos) async {
  await tester.enterText(find.byType(EditableText).first, digitos);
  await tester.pumpAndSettle();
  await tocar(tester, 'Crear la invitación');
}
