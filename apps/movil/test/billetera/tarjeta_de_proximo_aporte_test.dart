import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/billetera/tarjeta_de_proximo_aporte.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proxima_cuota.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/totales_por_moneda.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/resumen_de_compromisos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

ObligacionAbierta _cuota(
  String id,
  String monto,
  DateTime vence, {
  String moneda = 'BOB',
  ObligacionDelParticipanteEstadoEnum estado =
      ObligacionDelParticipanteEstadoEnum.PENDIENTE,
}) => ObligacionAbierta(
  obligacionId: id,
  grupoId: 'g1',
  periodoId: 'per-$id',
  pendiente: Importe(monto: monto, moneda: moneda),
  estado: estado,
  vence: vence,
);

const _grupos = [
  GrupoMio(
    grupoId: 'g1',
    participanteId: 'p1',
    estado: 'ACTIVO',
    nombre: 'Ahorro del barrio',
  ),
];

Future<GoRouter> _montar(
  WidgetTester tester,
  Widget hijo, {
  required Future<List<ObligacionAbierta>> Function() cuotas,
  List<GrupoMio> grupos = _grupos,
}) async {
  final router = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) => Scaffold(body: SingleChildScrollView(child: hijo)),
      ),
      GoRoute(
        path: '/pasanaku/obligaciones/:id/aportar',
        builder: (_, s) =>
            Scaffold(body: Text('pagar ${s.pathParameters['id']}')),
      ),
    ],
  );
  final overrides = <Override>[
    misGruposProvider.overrideWith((ref) async => grupos),
    misCuotasAbiertasProvider.overrideWith((ref) => cuotas()),
  ];
  await tester.pumpWidget(
    ProviderScope(
      retry: (r, e) => null,
      overrides: overrides,
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: router,
      ),
    ),
  );
  await tester.pumpAndSettle();
  return router;
}

/// H6.S1.M1 (próximo aporte) y H6.S2.M1 (resumen de compromisos). Cuatro estados cada uno.
/// Los datos de las cuotas vienen de un doble del proveedor: la lectura real se prueba en
/// `proxima_cuota` y en el servicio `aportes`.
void main() {
  final vence = DateTime(2026, 12, 20);

  group('Tu próximo aporte (Inicio)', () {
    testWidgets(
      'correcto: la cuota que vence primero, con importe, fecha y grupo',
      (tester) async {
        final router = await _montar(
          tester,
          const TarjetaDeProximoAporte(),
          cuotas: () async => [
            _cuota('o1', '500.00', vence),
            _cuota('o2', '300.00', DateTime(2027, 1, 20)),
          ],
        );
        expect(find.text('Tu próximo aporte'), findsOneWidget);
        expect(find.textContaining('500'), findsWidgets);
        expect(find.textContaining('Ahorro del barrio'), findsOneWidget);
        await tester.tap(find.byKey(const ValueKey('inicio-aportar')));
        await tester.pumpAndSettle();
        expect(find.text('pagar o1'), findsOneWidget);
        router.dispose();
      },
    );

    testWidgets('límite: una cuota vencida lo dice con palabras', (
      tester,
    ) async {
      await _montar(
        tester,
        const TarjetaDeProximoAporte(),
        cuotas: () async => [
          _cuota(
            'o1',
            '500.00',
            vence,
            estado: ObligacionDelParticipanteEstadoEnum.EN_MORA,
          ),
        ],
      );
      expect(find.textContaining('Venció el'), findsOneWidget);
    });

    testWidgets('vacío: sin cuotas orienta, no queda mudo', (tester) async {
      await _montar(
        tester,
        const TarjetaDeProximoAporte(),
        cuotas: () async => [],
      );
      expect(find.text('No tenés aportes pendientes'), findsOneWidget);
      expect(find.byKey(const ValueKey('inicio-aportar')), findsNothing);
    });

    testWidgets(
      'inválido: si la lectura cae no dice «al día» y deja reintentar',
      (tester) async {
        await _montar(
          tester,
          const TarjetaDeProximoAporte(),
          cuotas: () async => throw StateError('caído'),
        );
        expect(find.text('No pudimos leer tus aportes'), findsOneWidget);
        expect(find.text('No tenés aportes pendientes'), findsNothing);
        expect(find.text('Volver a intentar'), findsOneWidget);
      },
    );

    testWidgets('sin grupos no se dibuja nada', (tester) async {
      await _montar(
        tester,
        const TarjetaDeProximoAporte(),
        cuotas: () async => [_cuota('o1', '1.00', vence)],
        grupos: const [],
      );
      expect(find.text('Tu próximo aporte'), findsNothing);
    });
  });

  group('Lo que te toca pagar (Mi estado)', () {
    testWidgets('correcto: total por moneda, cuántas cuotas y la primera fecha', (
      tester,
    ) async {
      await _montar(
        tester,
        const ResumenDeCompromisos(),
        cuotas: () async => [
          _cuota('o1', '500.10', vence),
          _cuota('o2', '300.20', DateTime(2027, 1, 20)),
          _cuota('o3', '10.00', DateTime(2027, 2, 20), moneda: 'USD'),
        ],
      );
      expect(find.text('Lo que te toca pagar'), findsOneWidget);
      // Exacto en centavos: 500,10 + 300,20 = 800,30 y la otra moneda va aparte.
      expect(find.textContaining('800,30'), findsWidgets);
      expect(find.textContaining('10,00'), findsWidgets);
      expect(find.textContaining('3 cuotas abiertas'), findsOneWidget);
      await tester.tap(find.byKey(const ValueKey('compromisos-pagar')));
      await tester.pumpAndSettle();
      expect(find.text('pagar o1'), findsOneWidget);
    });

    testWidgets('vacío: sin cuotas dice por qué y qué esperar', (tester) async {
      await _montar(
        tester,
        const ResumenDeCompromisos(),
        cuotas: () async => [],
      );
      expect(find.text('No tenés aportes pendientes'), findsOneWidget);
    });

    testWidgets('error: no afirma que no debés nada', (tester) async {
      await _montar(
        tester,
        const ResumenDeCompromisos(),
        cuotas: () async => throw StateError('caído'),
      );
      expect(find.text('No pudimos leer tus aportes'), findsOneWidget);
    });
  });

  group('totalesPorMoneda', () {
    test('suma exacta en centavos, una por moneda y ordenada', () {
      final t = totalesPorMoneda([
        _cuota('a', '0.10', vence),
        _cuota('b', '0.20', vence),
        _cuota('c', '5.00', vence, moneda: 'USD'),
      ]);
      expect(t, [
        (moneda: 'BOB', monto: '0.30'),
        (moneda: 'USD', monto: '5.00'),
      ]);
    });
    test('sin cuotas no hay totales', () {
      expect(totalesPorMoneda(const []), isEmpty);
    });
  });
}
