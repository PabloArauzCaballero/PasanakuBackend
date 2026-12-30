import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_mis_datos.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_pedir_derecho.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_derechos.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun_mis_datos.dart';

/// CU-07 · «Mis datos» y el pedido, contra un DOBLE HTTP con la forma de auditoria 1.1.0 (correcto,
/// límite e inválido). Datos sintéticos.
void main() {
  Future<void> montar(
    WidgetTester t,
    Dio dio, {
    String inicial = '/datos',
  }) async {
    t.view.physicalSize = const Size(412, 2200);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final rutas = GoRouter(
      initialLocation: inicial,
      routes: [
        GoRoute(path: '/datos', builder: (_, _) => const PantallaDeMisDatos()),
        GoRoute(
          path: '/identidad/mis-datos/pedir',
          builder: (_, _) => const PantallaDePedirDerecho(),
        ),
      ],
    );
    await t.pumpWidget(
      ProviderScope(
        retry: (_, _) => null,
        overrides: [dioProvider.overrideWithValue(dio)],
        child: MaterialApp.router(
          theme: temaDesde(Tokens.claro, Brightness.light),
          routerConfig: rutas,
        ),
      ),
    );
    await t.pumpAndSettle();
  }

  Future<void> abrirFormulario(WidgetTester t) async {
    await t.tap(find.text(TextosDeDerechos.pedir));
    await t.pumpAndSettle();
  }

  Future<void> tocarEnviar(WidgetTester t) async {
    await t.ensureVisible(find.text(TextosDeDerechos.enviar));
    await t.tap(find.text(TextosDeDerechos.enviar));
    await t.pumpAndSettle();
  }

  testWidgets(
    'correcto: muestra cada pedido con su plazo y la respuesta; un borrado aprobado no dice que ya se hizo',
    (t) async {
      await montar(t, servidorDeMisDatos().dio);
      expect(find.text('Corregir un dato'), findsOneWidget);
      expect(find.text('Respondido'), findsOneWidget);
      expect(
        find.text('Corregimos tu apellido como lo pediste.'),
        findsOneWidget,
      );
      expect(find.text('Aprobado, en proceso'), findsOneWidget);
      expect(find.text(TextosDeDerechos.borradoAprobado), findsOneWidget);
      expect(find.textContaining('Te respondemos hasta el'), findsOneWidget);
    },
  );

  testWidgets('límite: sin pedidos, lo dice y ofrece hacer uno', (t) async {
    await montar(t, servidorDeMisDatos(pedidos: const []).dio);
    expect(find.text(TextosDeDerechos.vacioTitulo), findsOneWidget);
    expect(find.text(TextosDeDerechos.pedir), findsOneWidget);
  });

  testWidgets('inválido: un error se puede reintentar', (t) async {
    final s = servidorDeMisDatos()..caido = true;
    await montar(t, s.dio);
    expect(find.textContaining('Volver a intentar'), findsOneWidget);
    s.caido = false;
    await t.tap(find.textContaining('Volver a intentar'));
    await t.pumpAndSettle();
    expect(find.text('Corregir un dato'), findsOneWidget);
  });

  testWidgets(
    'correcto: pide una sola vez, sin mandar quién es, y vuelve con el pedido en la lista',
    (t) async {
      final s = servidorDeMisDatos(pedidos: const []);
      await montar(t, s.dio);
      await abrirFormulario(t);
      await t.tap(find.text('Ver mis datos'));
      await t.enterText(find.byType(TextField), '  Quiero saber qué guardan  ');
      await tocarEnviar(t);
      expect(s.enviados, hasLength(1));
      expect(s.enviados.single.$1, {
        'tipo': 'ACCESO',
        'descripcion': 'Quiero saber qué guardan',
      });
      expect(find.textContaining(TextosDeDerechos.enviadoTitulo), findsWidgets);
      expect(find.text('Quiero saber qué guardan'), findsOneWidget);
    },
  );

  testWidgets('inválido: marca cada campo y no llama', (t) async {
    final s = servidorDeMisDatos();
    await montar(t, s.dio);
    await abrirFormulario(t);
    await t.enterText(find.byType(TextField), 'corto');
    await tocarEnviar(t);
    expect(find.text(TextosDeDerechos.eligeUno), findsOneWidget);
    expect(find.text(TextosDeDerechos.cortoOLargo), findsOneWidget);
    // Ya hay un borrado abierto: se dice antes de mandar otro.
    await t.tap(find.text('Borrar mis datos'));
    await t.enterText(find.byType(TextField), 'Quiero que borren todo');
    await tocarEnviar(t);
    expect(find.text(TextosDeDerechos.yaAbierto), findsOneWidget);
    expect(s.enviados, isEmpty);
  });

  testWidgets(
    'al pedir borrar dice qué se conserva, cuánto y por qué, antes de enviar',
    (t) async {
      await montar(t, servidorDeMisDatos(pedidos: const []).dio);
      await abrirFormulario(t);
      expect(find.text(TextosDeDerechos.conservaTitulo), findsNothing);
      await t.tap(find.text('Borrar mis datos'));
      await t.pumpAndSettle();
      expect(find.text(TextosDeDerechos.conservaTitulo), findsOneWidget);
      expect(
        find.textContaining(
          'Tus movimientos y pagos: hasta 15 años (Código de Comercio art. 52).',
        ),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'sin señal: lo escrito queda y reintentar usa la misma clave; un rechazo la suelta',
    (t) async {
      final s = servidorDeMisDatos(pedidos: const [])..respuestaAlPedir = 503;
      await montar(t, s.dio);
      await abrirFormulario(t);
      await t.tap(find.text('Llevarme mis datos'));
      await t.enterText(find.byType(TextField), 'Quiero una copia de todo');
      await tocarEnviar(t);
      expect(find.text(TextosDeDerechos.falloTitulo), findsOneWidget);
      expect(find.text('Quiero una copia de todo'), findsOneWidget);
      s.respuestaAlPedir = 422;
      await tocarEnviar(t);
      expect(find.text(TextosDeDerechos.yaAbierto), findsOneWidget);
      s.respuestaAlPedir = 201;
      await tocarEnviar(t);
      final claves = [for (final e in s.enviados) e.$2];
      expect(claves, hasLength(3));
      expect(claves[1], claves[0]);
      expect(claves[2], isNot(claves[0]));
    },
  );
}
