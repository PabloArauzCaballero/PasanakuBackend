import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu188_abrir_enlace.dart';
import 'package:aportaya_movil/pantallas/enlaces/pantalla_enlace_corto.dart';
import 'package:aportaya_movil/pantallas/enlaces/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

const _enlace = (via: 'q', codigo: 'Ab3dEf7hJk');

Future<List<Uri>> _montar(
  WidgetTester tester,
  Future<Uri?> Function() destino, {
  bool abre = true,
}) async {
  final abiertas = <Uri>[];
  final router = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) => const PantallaEnlaceCorto(enlace: _enlace),
      ),
      GoRoute(
        path: '/pasanaku/unirse/:codigo',
        builder: (_, s) => Text('unirse ${s.pathParameters['codigo']}'),
      ),
      GoRoute(path: '/billetera/inicio', builder: (_, _) => const Text('casa')),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      overrides: [
        destinoDeEnlaceProvider(_enlace).overrideWith((ref) => destino()),
        hostDeLaWebProvider.overrideWithValue('app.ejemplo.test'),
        abrirAfueraProvider.overrideWithValue((uri) async {
          abiertas.add(uri);
          return abre;
        }),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: router,
      ),
    ),
  );
  await tester.pumpAndSettle(const Duration(milliseconds: 100));
  return abiertas;
}

void main() {
  testWidgets('CU-188 · destino propio: abre la pantalla', (tester) async {
    final abiertas = await _montar(
      tester,
      () async =>
          Uri.parse('https://app.ejemplo.test/#/pasanaku/unirse/abc.def'),
    );
    expect(find.text('unirse abc.def'), findsOneWidget);
    expect(abiertas, isEmpty);
  });

  testWidgets('CU-188 · destino ajeno: abre el navegador una vez', (
    tester,
  ) async {
    final abiertas = await _montar(
      tester,
      () async => Uri.parse('https://otro.ejemplo.test/promo'),
    );
    expect(abiertas, [Uri.parse('https://otro.ejemplo.test/promo')]);
    expect(find.text('casa'), findsOneWidget);
  });

  testWidgets('CU-188 · si el teléfono no abre, queda el botón', (
    tester,
  ) async {
    final abiertas = await _montar(
      tester,
      () async => Uri.parse('https://otro.ejemplo.test/promo'),
      abre: false,
    );
    expect(find.text(TextosDeEnlace.afuera), findsOneWidget);
    await tester.tap(find.text(TextosDeEnlace.abrir));
    await tester.pumpAndSettle();
    expect(abiertas, hasLength(2));
  });

  testWidgets('CU-188 · no disponible: se explica y hay salida', (
    tester,
  ) async {
    await _montar(tester, () async => null);
    expect(find.text(TextosDeEnlace.noDisponible), findsOneWidget);
    expect(find.text(TextosDeEnlace.alInicio), findsOneWidget);
  });

  testWidgets('CU-188 · error: se puede reintentar', (tester) async {
    await _montar(tester, () async => throw Exception('sin red'));
    expect(find.text('Volver a intentar'), findsOneWidget);
  });
}
