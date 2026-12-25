import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/alianzas/encabezado_de_la_tienda.dart';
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
    expect(find.byType(EncabezadoDeLaTienda), findsOneWidget);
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
    await tester.tap(find.descendant(of: barra, matching: find.text('Perfil')));
    await tester.pumpAndSettle();
    expect(router.state.uri.toString(), '/identidad/perfil');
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
    expect(find.byType(EncabezadoDeLaTienda), findsNothing);
  });

  testWidgets(
    'a 320 px la barra real (Inicio · Grupos · [QR] · Tienda · Perfil) tiene el QR al centro y pasa el área táctil',
    (tester) async {
      tester.view.physicalSize = const Size(320, 700);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      final semantica = tester.ensureSemantics();
      final router = crearEnrutador(
        inicial: '/alianzas/tienda',
        sesion: await sesionActivaDePrueba(),
      );
      await tester.pumpWidget(appCon(router));
      await tester.pumpAndSettle();
      final rect = tester.getRect(barra);
      final qr = tester.getRect(find.byKey(const ValueKey('accion-central')));
      expect((qr.center.dx - rect.center.dx).abs(), lessThan(0.5));
      expect(
        find.descendant(of: barra, matching: find.text('Movimientos')),
        findsNothing,
      );
      await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
      semantica.dispose();
    },
  );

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
