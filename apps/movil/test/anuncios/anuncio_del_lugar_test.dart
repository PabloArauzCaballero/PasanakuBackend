import 'dart:async';

import 'package:aportaya_movil/pantallas/anuncios/anuncio_del_lugar.dart';
import 'package:aportaya_movil/pantallas/anuncios/dominio/anuncio.dart';
import 'package:aportaya_movil/pantallas/anuncios/textos.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'doble_del_gateway.dart';

const _titulo = 'Dos por uno en marraquetas';

/// CU-113 en la app · los tres niveles del contrato, contra un doble del gateway.
void main() {
  late GatewayDeAnuncios gateway;
  setUp(() => gateway = GatewayDeAnuncios(anuncio: anuncioSintetico()));

  Future<void> abrir(WidgetTester tester, Widget hijo) async {
    await tester.pumpWidget(
      conApp(
        Scaffold(body: hijo),
        dio: dioSimulado().dio..httpClientAdapter = gateway,
        movimientoReducido: true,
      ),
    );
    await asentar(tester);
    await tester.pump(const Duration(seconds: 1));
  }

  Widget lista({double antes = 0, double despues = 400}) => ListView(
    children: [
      SizedBox(height: antes),
      const AnuncioDelLugar(LugarDeAnuncio.grupos),
      SizedBox(height: despues),
    ],
  );

  test(
    'la lista de lugares es cerrada: ni pagar, ni retirar, ni confirmar',
    () {
      expect(LugarDeAnuncio.values.map((l) => l.codigo), ['INICIO', 'GRUPOS']);
    },
  );

  testWidgets('correcto: se ve marcado como publicidad y de quién es', (
    tester,
  ) async {
    await abrir(tester, lista());

    expect(find.text(TextosDeAnuncios.marca), findsOne);
    expect(find.text(TextosDeAnuncios.de('Panadería Sintética')), findsOne);
    expect(find.text(_titulo), findsOne);
    expect(gateway.vistas.single.path, contains('/lugares/GRUPOS/'));
    expect(
      gateway.vistas.single.headers.keys.map((k) => k.toLowerCase()),
      contains('idempotency-key'),
    );
  });

  testWidgets('correcto: el lector lo anuncia como publicidad, con botón', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await abrir(tester, lista());

    expect(
      tester.getSemantics(find.bySemanticsLabel(RegExp('^Publicidad'))),
      isSemantics(isButton: true, hasTapAction: true),
    );
    await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
    await expectLater(tester, meetsGuideline(textContrastGuideline));
    semantica.dispose();
  });

  testWidgets('correcto: tocarlo cuenta el toque y abre la tienda', (
    tester,
  ) async {
    final rutas = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (_, _) => Scaffold(body: lista()),
        ),
        GoRoute(
          path: '/tienda/:socioId',
          name: 'alianzas.socio',
          builder: (_, e) => Text('tienda ${e.pathParameters['socioId']}'),
        ),
      ],
    );
    addTearDown(rutas.dispose);
    await tester.pumpWidget(
      conApp(
        Router.withConfig(config: rutas),
        dio: dioSimulado().dio..httpClientAdapter = gateway,
        movimientoReducido: true,
      ),
    );
    await asentar(tester);

    // Recién apareció: el dedo que iba a otra cosa no abre un anuncio.
    await tester.tap(find.text(_titulo), warnIfMissed: false);
    await tester.pump();
    expect(gateway.toques, isEmpty);

    await tester.pump(const Duration(seconds: 1));
    await tester.tap(find.text(_titulo));
    await asentar(tester);

    expect(find.text('tienda $socioSintetico'), findsOne);
    expect(gateway.toques.single.path, contains(vistaSintetica));
  });

  testWidgets('límite: sin tienda se muestra igual, pero no es un botón', (
    tester,
  ) async {
    gateway.anuncio = anuncioSintetico(conTienda: false);
    await abrir(tester, lista());

    expect(find.text(_titulo), findsOne);
    expect(find.text(TextosDeAnuncios.verTienda), findsNothing);
    await tester.tap(find.text(_titulo));
    await asentar(tester);
    expect(gateway.toques, isEmpty);
  });

  testWidgets('límite: fuera de la vista no se pide; al llegar, una sola vez', (
    tester,
  ) async {
    await abrir(tester, lista(antes: 1200, despues: 1200));
    expect(gateway.vistas, isEmpty);

    await tester.drag(find.byType(ListView), const Offset(0, -900));
    await asentar(tester);
    expect(gateway.vistas, hasLength(1));

    await tester.drag(find.byType(ListView), const Offset(0, 900));
    await asentar(tester);
    await tester.drag(find.byType(ListView), const Offset(0, -900));
    await asentar(tester);
    expect(gateway.vistas, hasLength(1));
  });

  testWidgets('límite: si apenas asoma, no se cobra una vista', (tester) async {
    // La pantalla de prueba mide 600: quedan 50 libres.
    await abrir(tester, lista(antes: 550));
    expect(gateway.vistas, isEmpty);
  });

  testWidgets('límite: al final de la lista también llega a pedirse', (
    tester,
  ) async {
    await abrir(
      tester,
      ListView(
        children: const [
          SizedBox(height: 900),
          AnuncioDelLugar(LugarDeAnuncio.grupos, alFinal: true),
        ],
      ),
    );
    expect(gateway.vistas, isEmpty);
    await tester.drag(find.byType(ListView), const Offset(0, -900));
    await asentar(tester);
    expect(gateway.vistas, hasLength(1));
  });

  testWidgets('límite: en una pestaña que no está al frente no se pide', (
    tester,
  ) async {
    await abrir(tester, TickerMode(enabled: false, child: lista()));
    expect(gateway.vistas, isEmpty);
  });

  testWidgets('límite: con otra persona en la sesión, el anuncio se va', (
    tester,
  ) async {
    await abrir(tester, lista());
    expect(find.text(_titulo), findsOne);
    gateway.anuncio = null;
    final contenedor = ProviderScope.containerOf(
      tester.element(find.byType(AnuncioDelLugar)),
    );
    await contenedor
        .read(sesionProvider)
        .abrir(acceso: 'otro-sintetico', refresco: 'otro-refresco-sintetico');
    await asentar(tester);
    expect(find.text(_titulo), findsNothing);

    unawaited(
      contenedor.read(anuncioProvider(LugarDeAnuncio.grupos).notifier).pedir(),
    );
    await asentar(tester);
    final claves = gateway.vistas.map((p) => p.headers['Idempotency-Key']);
    expect(claves, hasLength(2));
    expect(claves.toSet(), hasLength(2));
  });

  for (final (caso, estado) in [
    ('no hay anuncio', 404),
    ('el servicio falla', 500),
    ('el permiso no alcanza', 403),
  ]) {
    testWidgets('inválido: $caso ⇒ ni hueco, ni error, ni reintento', (
      tester,
    ) async {
      gateway
        ..anuncio = null
        ..estado = estado;
      await abrir(tester, lista());

      expect(find.text(TextosDeAnuncios.marca), findsNothing);
      expect(
        tester
            .getSize(find.byType(AnuncioDelLugar, skipOffstage: false))
            .height,
        0,
      );
      expect(gateway.vistas, hasLength(1));
    });
  }

  testWidgets('inválido: si tarda demasiado, no aparece después', (
    tester,
  ) async {
    gateway.demora = const Duration(seconds: 20);
    await abrir(tester, lista());
    await tester.pump(const Duration(seconds: 30));
    expect(find.text(_titulo), findsNothing);
  });

  testWidgets('inválido: sin su imagen se muestra con el texto', (
    tester,
  ) async {
    await abrir(tester, lista());
    expect(find.byType(Image), findsNothing);
    expect(find.text(_titulo), findsOne);
  });
}
