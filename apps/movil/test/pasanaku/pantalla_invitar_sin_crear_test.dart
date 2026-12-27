import 'dart:convert';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_invitar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// `invitarAlGrupo` contesta 503 `AP-CU69-20` cuando no pudo crear la invitación (grupos.yaml 3.9.0,
/// #1200): no se envió nada y se puede reintentar. Antes salía un 201 y la app decía «Invitación
/// creada». El servidor es un doble declarado: contesta lo que dice la cola [_Servidor.respuestas].
const _telefono = '70000002';
const _creada = {
  'invitacionId': '22222222-2222-4222-8222-222222222222',
  'mensaje': 'x',
  'enlace':
      'aportaya://unirse/11111111-1111-4111-8111-111111111111.'
      'aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa',
  'expiraEn': '2026-10-13T15:30:00Z',
};

void main() {
  test('el texto dice que no se envió nada y cuándo reintentar', () {
    final m = mensajeDe('AP-CU69-20', estado: 503);
    expect(m, contains('no se envió nada'));
    expect(m, contains('Esperá un minuto'));
    expect(m, isNot(mensajeDe('AP-CU69-99', estado: 503)));
  });

  testWidgets('correcto: no figura como creada, conserva el teléfono y '
      '«Volver a intentar» la manda de nuevo', (tester) async {
    final servidor = _Servidor([(503, 'AP-CU69-20'), (201, null)]);
    await _montar(tester, servidor);
    await _invitar(tester);

    expect(find.text('No se creó la invitación'), findsOneWidget);
    expect(find.textContaining('no se envió nada'), findsOneWidget);
    expect(find.text('Invitación creada'), findsNothing);
    expect(find.text(_telefono), findsOneWidget);

    await _reintentar(tester);
    expect(find.text('Invitación creada'), findsOneWidget);
    expect(servidor.telefonos, ['+591$_telefono', '+591$_telefono']);
    expect(servidor.claves.toSet(), hasLength(1), reason: 'misma operación');
  });

  testWidgets('límite: si vuelve a fallar, sigue sin crearse y con el teléfono '
      'escrito', (tester) async {
    final servidor = _Servidor([(503, 'AP-CU69-20'), (503, 'AP-CU69-20')]);
    await _montar(tester, servidor);
    await _invitar(tester);
    await _reintentar(tester);

    expect(servidor.telefonos, hasLength(2));
    expect(find.text('No se creó la invitación'), findsOneWidget);
    expect(find.text('Invitación creada'), findsNothing);
    expect(find.text(_telefono), findsOneWidget);
  });

  testWidgets('inválido: un rechazo definitivo no se manda de nuevo solo', (
    tester,
  ) async {
    final servidor = _Servidor([(409, 'AP-CU69-03')]);
    await _montar(tester, servidor);
    await _invitar(tester);
    expect(find.text('No se creó la invitación'), findsNothing);

    await _reintentar(tester);
    expect(servidor.telefonos, hasLength(1));
    expect(find.text(_telefono), findsOneWidget);
  });
}

Future<void> _montar(WidgetTester tester, _Servidor servidor) async {
  tester.view.physicalSize = const Size(400, 1600);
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
        home: const PantallaInvitar(
          grupoId: '11111111-1111-4111-8111-111111111111',
        ),
      ),
    ),
  );
  await asentar(tester);
}

Future<void> _invitar(WidgetTester tester) async {
  await tester.enterText(find.byType(EditableText).first, _telefono);
  await asentar(tester);
  await tester.tap(find.text('Crear la invitación'));
  await asentar(tester);
}

Future<void> _reintentar(WidgetTester tester) async {
  await tester.ensureVisible(find.text('Volver a intentar'));
  await tester.tap(find.text('Volver a intentar'));
  await asentar(tester);
}

/// Contesta en orden y anota con qué clave y a qué teléfono se pidió cada invitación.
class _Servidor extends Interceptor {
  _Servidor(this.respuestas);

  final List<(int, String?)> respuestas;
  final telefonos = <Object?>[];
  final claves = <Object?>[];

  @override
  void onRequest(RequestOptions options, RequestInterceptorHandler handler) {
    if (!options.path.endsWith('/invitaciones')) return handler.next(options);
    // La lista de «Invitaciones sin usar» no es parte de estos casos: vacía.
    if (options.method == 'GET') {
      return handler.resolve(
        Response<Object>(
          requestOptions: options,
          statusCode: 200,
          data: const {'invitaciones': <Object>[]},
        ),
      );
    }
    final (estado, codigo) = respuestas[telefonos.length];
    telefonos.add(
      (jsonDecode(options.data as String) as Map)['telefonoInvitado'],
    );
    claves.add(options.headers['Idempotency-Key']);
    final respuesta = Response<Object>(
      requestOptions: options,
      statusCode: estado,
      data: codigo == null ? _creada : {'codigo': codigo, 'trazaId': 't-1'},
    );
    if (codigo == null) return handler.resolve(respuesta);
    handler.reject(
      DioException.badResponse(
        statusCode: estado,
        requestOptions: options,
        response: respuesta,
      ),
      true, // que pase por la traducción de errores de la app, como una respuesta real
    );
  }
}
