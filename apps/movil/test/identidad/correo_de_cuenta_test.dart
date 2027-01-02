import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/correo_de_la_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/correo_del_perfil.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_correo_de_cuenta.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_correo.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'servidor_del_correo.dart';

/// CU-09 §6 · agregar o cambiar el correo desde el perfil, contra un doble declarado.
void main() {
  late ServidorDelCorreo servidor;

  Future<void> abrir(
    WidgetTester tester, {
    String? correo,
    bool perfilCaido = false,
    Duration espera = const Duration(seconds: 60),
  }) async {
    tester.view.physicalSize = const Size(1170, 2532);
    tester.view.devicePixelRatio = 3;
    addTearDown(tester.view.reset);
    servidor = ServidorDelCorreo()
      ..correo = correo
      ..fallaElPerfil = perfilCaido;
    final (:dio, adaptador: _) = dioSimulado();
    dio.httpClientAdapter = servidor;
    final sesion = await sesionActivaDePrueba();
    addTearDown(sesion.dispose);
    final rutas = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (_, _) => const Scaffold(body: CorreoDeLaCuenta()),
        ),
        GoRoute(
          path: '/identidad/correo',
          builder: (_, _) => const PantallaCorreoDeCuenta(),
        ),
      ],
    );
    addTearDown(rutas.dispose);
    await tester.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [
          sesionProvider.overrideWithValue(sesion),
          almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
          dioProvider.overrideWithValue(dio),
          esperaParaOtroCorreoProvider.overrideWithValue(espera),
        ],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: rutas,
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  Future<void> tocar(WidgetTester tester, String texto) async {
    final boton = find.text(texto).last;
    await tester.ensureVisible(boton);
    await tester.pumpAndSettle();
    await tester.tap(boton);
    await tester.pump(const Duration(milliseconds: 500));
    await tester.pump(const Duration(milliseconds: 500));
  }

  Future<void> pedirCodigo(WidgetTester tester) async {
    final campos = find.byType(TextField);
    await tester.enterText(campos.at(0), 'rosa@example.com');
    await tester.enterText(campos.at(1), 'Clave-sintetica-2027');
    await tester.pump();
    await tocar(tester, TextosDelCorreo.enviar);
  }

  testWidgets('la espera de 24 horas se dice antes de confirmar', (
    tester,
  ) async {
    await abrir(tester);
    await tocar(tester, TextosDelCorreo.agregar);
    expect(find.text(TextosDelCorreo.antesDeConfirmar), findsOneWidget);
    await pedirCodigo(tester);
    expect(find.byType(CampoOTP), findsOneWidget);
    expect(find.text(TextosDelCorreo.antesDeConfirmar), findsOneWidget);
  });

  testWidgets('recién pedido el código, se dice cuánto falta para otro', (
    tester,
  ) async {
    tester.platformDispatcher.accessibilityFeaturesTestValue =
        const FakeAccessibilityFeatures(disableAnimations: true);
    addTearDown(tester.platformDispatcher.clearAllTestValues);
    await abrir(tester);
    await tocar(tester, TextosDelCorreo.agregar);
    await pedirCodigo(tester);
    expect(find.textContaining('Podés pedir otro código en'), findsOneWidget);
    // La frase con movimiento reducido no puede decir «en falta».
    expect(find.textContaining('en falta'), findsNothing);
    expect(find.text(TextosDelCorreo.pedirOtroCodigo), findsNothing);
  });

  testWidgets('si no llegó, se pide otro para el mismo correo', (tester) async {
    await abrir(tester, espera: Duration.zero);
    await tocar(tester, TextosDelCorreo.agregar);
    await pedirCodigo(tester);
    await tocar(tester, TextosDelCorreo.pedirOtroCodigo);
    expect(servidor.pedidos.map((p) => p['correo']), [
      'rosa@example.com',
      'rosa@example.com',
    ]);
    expect(find.byType(CampoOTP), findsOneWidget);
  });

  testWidgets('sin correo: se le ofrece agregarlo y queda confirmado', (
    tester,
  ) async {
    await abrir(tester);
    expect(find.text(TextosDelCorreo.ofrecer), findsOneWidget);
    await tocar(tester, TextosDelCorreo.agregar);
    await pedirCodigo(tester);
    expect(servidor.pedidos.single['correo'], 'rosa@example.com');
    expect(find.text(destinoDelCorreo), findsOneWidget);

    final codigo = find.descendant(
      of: find.byType(CampoOTP),
      matching: find.byType(TextField),
    );
    await tester.enterText(codigo.first, '123456');
    await tester.pumpAndSettle();
    expect(find.text(TextosDelCorreo.listo), findsOneWidget);
    expect(find.text(TextosDelCorreo.listoDetalle), findsOneWidget);

    await tocar(tester, TextosDelCorreo.volver);
    await tester.pumpAndSettle();
    expect(find.text(TextosDelCorreo.ofrecer), findsNothing);
    expect(find.text('rosa@example.com'), findsOneWidget);
  });

  testWidgets('con correo: se muestra y se puede cambiar', (tester) async {
    await abrir(tester, correo: 'antes@example.com');
    expect(find.text('antes@example.com'), findsOneWidget);
    expect(find.text(TextosDelCorreo.ofrecer), findsNothing);
    await tocar(tester, TextosDelCorreo.cambiar);
    await tester.pumpAndSettle();
    expect(find.text(TextosDelCorreo.enviar), findsOneWidget);
  });

  testWidgets('sin conexión al perfil: se dice y se puede reintentar', (
    tester,
  ) async {
    await abrir(tester, perfilCaido: true);
    expect(find.text(TextosDelCorreo.reintentar), findsOneWidget);
    expect(find.text(TextosDelCorreo.ofrecer), findsNothing);
  });

  for (final (codigo, mensaje) in [
    ('AP-CU09-01', TextosDelCorreo.claveNoCoincide),
    ('AP-CU09-16', TextosDelCorreo.muchosPedidos),
    ('AP-CU09-17', TextosDelCorreo.yaEsTuCorreo),
    ('AP-CU09-15', TextosDelCorreo.noSePuede),
  ]) {
    testWidgets('el rechazo $codigo se dice y conserva lo escrito', (
      tester,
    ) async {
      await abrir(tester);
      await tocar(tester, TextosDelCorreo.agregar);
      servidor.fallaAlPedir = codigo;
      await pedirCodigo(tester);
      expect(find.text(mensaje), findsOneWidget);
      expect(find.text('rosa@example.com'), findsOneWidget);
    });
  }

  testWidgets('un correo mal escrito no se manda', (tester) async {
    await abrir(tester);
    await tocar(tester, TextosDelCorreo.agregar);
    await tester.enterText(find.byType(TextField).at(0), 'rosa@');
    await tocar(tester, TextosDelCorreo.enviar);
    expect(servidor.pedidos, isEmpty);
  });
}
