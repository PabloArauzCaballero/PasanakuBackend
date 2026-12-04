import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// CORR-C (D1-b, H4): la tienda de aliados se encuentra desde la barra principal y es una
/// pestaña (la barra sigue a la vista). Lo que muestra lo prueba `test/alianzas/tienda_test.dart`
/// contra el contrato; acá, con un catálogo vacío del doble, solo la navegación.
void main() {
  Dio catalogoVacio() {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(200, {
        'items': <Object>[],
        'proximoFecha': null,
        'proximoId': null,
      }),
    );
    return dio;
  }

  Widget appCon(GoRouter router, {Brightness brillo = Brightness.light}) =>
      ProviderScope(
        overrides: [dioProvider.overrideWithValue(catalogoVacio())],
        child: MaterialApp.router(
          theme: temaDesde(
            brillo == Brightness.light ? Tokens.claro : Tokens.oscuro,
            brillo,
          ),
          routerConfig: router,
        ),
      );

  void comoTelefono(WidgetTester tester) {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 2.625;
    addTearDown(tester.view.reset);
  }

  final barra = find.byType(BarraPestanas);

  testWidgets('la barra tiene «Tienda» y abre la tienda de aliados', (
    tester,
  ) async {
    comoTelefono(tester);
    final router = crearEnrutador(
      inicial: '/billetera/inicio',
      sesion: await sesionActivaDePrueba(),
    );
    await tester.pumpWidget(appCon(router));
    await tester.pumpAndSettle();

    final pestana = find.descendant(of: barra, matching: find.text('Tienda'));
    expect(pestana, findsOneWidget);
    await tester.tap(pestana);
    await tester.pumpAndSettle();

    expect(router.state.uri.toString(), '/alianzas/tienda');
    expect(find.text('Tienda de aliados'), findsWidgets);
    expect(find.text('Todavía no hay ofertas de aliados'), findsOneWidget);
    // La barra sigue a la vista: es una pestaña, no una pantalla encima.
    expect(barra, findsOneWidget);
  });

  testWidgets('desde la tienda se vuelve a los grupos y a las otras pestañas', (
    tester,
  ) async {
    comoTelefono(tester);
    final router = crearEnrutador(
      inicial: '/alianzas/tienda',
      sesion: await sesionActivaDePrueba(),
    );
    await tester.pumpWidget(appCon(router));
    await tester.pumpAndSettle();

    await tester.tap(find.byKey(const ValueKey('tienda-ir-a-mis-grupos')));
    await tester.pumpAndSettle();
    expect(router.state.uri.toString(), '/pasanaku/mi-estado');

    await tester.tap(find.descendant(of: barra, matching: find.text('Tienda')));
    await tester.pumpAndSettle();
    await tester.tap(
      find.descendant(of: barra, matching: find.text('Movimientos')),
    );
    await tester.pumpAndSettle();
    expect(router.state.uri.toString(), startsWith('/billetera/extracto'));
  });

  testWidgets('sin sesión, la tienda lleva al ingreso (ruta privada)', (
    tester,
  ) async {
    final router = crearEnrutador(
      inicial: '/alianzas/tienda',
      sesion: await sesionAnonimaDePrueba(),
    );
    await tester.pumpWidget(appCon(router));
    await tester.pumpAndSettle();
    expect(router.state.uri.toString(), isNot(startsWith('/alianzas/')));
    expect(find.text('Tienda de aliados'), findsNothing);
  });

  testWidgets('en oscuro también se dibuja', (tester) async {
    comoTelefono(tester);
    final router = crearEnrutador(
      inicial: '/alianzas/tienda',
      sesion: await sesionActivaDePrueba(),
    );
    await tester.pumpWidget(appCon(router, brillo: Brightness.dark));
    await tester.pumpAndSettle();
    expect(find.text('Todavía no hay ofertas de aliados'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });
}
