import 'dart:async';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/navegacion/url_en_web.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// UX-M-26 (H8.S2.M11 / H12.S3.M3): en la web, la URL refleja la pantalla empujada.
/// La URL que ve el navegador es la que el enrutador entrega en
/// `restoreRouteInformation`; esto la lee igual que el motor web.
///
/// Tres niveles: correcto (push → la URL es la de la pantalla empujada), límite (al
/// volver, la URL vuelve a la de abajo), inválido (esa URL abierta como enlace directo
/// sin sesión no muestra la pantalla privada: va al ingreso con `volver`; con sesión
/// abre la misma pantalla). Es la mitigación del aviso de go_router («la URL de una
/// ruta empujada no siempre se puede abrir como enlace»).
const _grupo = 'c6900000-0000-4000-8000-0000000000f1';
const _empujada = '/pasanaku/grupos/$_grupo/cobrar';

Future<GoRouter> _montar(
  WidgetTester t,
  String inicial, {
  bool activa = true,
}) async {
  final (:dio, adaptador: _) = dioSimulado();
  final router = crearEnrutador(
    inicial: inicial,
    sesion: activa
        ? await sesionActivaDePrueba()
        : await sesionAnonimaDePrueba(),
  );
  await t.pumpWidget(
    ProviderScope(
      retry: (r, e) => null,
      overrides: [dioProvider.overrideWithValue(dio)],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: router,
      ),
    ),
  );
  await asentar(t);
  return router;
}

String _urlDelNavegador(GoRouter router) => router.routeInformationParser
    .restoreRouteInformation(router.routerDelegate.currentConfiguration)!
    .uri
    .path;

void main() {
  tearDown(() => GoRouter.optionURLReflectsImperativeAPIs = false);

  testWidgets(
    'sin el ajuste (línea base de go_router), push deja la URL de abajo',
    (t) async {
      final router = await _montar(t, '/pasanaku/mi-estado');
      unawaited(router.push(_empujada));
      await asentar(t);
      expect(_urlDelNavegador(router), '/pasanaku/mi-estado');
    },
  );

  testWidgets('correcto: con el ajuste, la URL es la de la pantalla empujada', (
    t,
  ) async {
    urlReflejaLaPantallaEmpujada();
    final router = await _montar(t, '/pasanaku/mi-estado');
    unawaited(router.push(_empujada));
    await asentar(t);
    expect(_urlDelNavegador(router), _empujada);
  });

  testWidgets('límite: al volver, la URL vuelve a la pantalla de abajo', (
    t,
  ) async {
    urlReflejaLaPantallaEmpujada();
    final router = await _montar(t, '/pasanaku/mi-estado');
    unawaited(router.push(_empujada));
    await asentar(t);
    router.pop();
    await asentar(t);
    expect(_urlDelNavegador(router), '/pasanaku/mi-estado');
  });

  testWidgets(
    'inválido: esa URL como enlace directo sin sesión va al ingreso con volver',
    (t) async {
      urlReflejaLaPantallaEmpujada();
      final router = await _montar(t, _empujada, activa: false);
      expect(router.state.uri.path, startsWith('/ingreso'));
      expect(router.state.uri.queryParameters['volver'], _empujada);
    },
  );

  testWidgets(
    'con sesión, la URL empujada abre la misma pantalla como enlace',
    (t) async {
      urlReflejaLaPantallaEmpujada();
      final router = await _montar(t, _empujada);
      expect(router.state.uri.path, _empujada);
      expect(_urlDelNavegador(router), _empujada);
    },
  );
}
