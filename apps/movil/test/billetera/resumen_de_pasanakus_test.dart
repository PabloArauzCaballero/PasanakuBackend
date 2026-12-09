import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/billetera/resumen_de_pasanakus.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// «Tus pasanakus» en el inicio (2026-10-21): avisos de lo que pide atención, «todo
/// al día» o cómo entrar a un grupo. Datos sintéticos.
Map<String, dynamic> _grupo(String id, String nombre, String estado) => {
  'grupoId': id,
  'participanteId': 'p-$id',
  'estado': estado,
  'nombreDelGrupo': nombre,
};

/// El estado de aporte de un participante (`consultarEstadoDelParticipante`), sintético.
void _estado(
  DioAdapter a,
  String participanteId, {
  bool alDia = true,
  String deuda = '0.00',
  String porAportar = '0.00',
}) => a.onGet(
  '/aportes/participantes/$participanteId/estado',
  (s) => s.reply(200, {
    'alDia': alDia,
    'totalAportado': '500.00',
    'deudaVigente': deuda,
    'porAportar': porAportar,
    'obligacionesAbiertas': porAportar == '0.00' ? 0 : 1,
    'moneda': 'BOB',
  }),
);

Future<GoRouter> _montar(WidgetTester tester, Dio dio) async {
  final router = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) => const Scaffold(
          body: SingleChildScrollView(child: ResumenDePasanakus()),
        ),
      ),
      GoRoute(
        path: '/pasanaku/grupos/:grupoId',
        builder: (_, s) =>
            Scaffold(body: Text('grupo ${s.pathParameters['grupoId']}')),
      ),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      retry: (r, e) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: router,
      ),
    ),
  );
  await asentar(tester);
  return router;
}

void main() {
  group('Tus pasanakus en el inicio', () {
    testWidgets(
      'correcto: un aviso por grupo que pide algo; el activo no avisa',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [
            _grupo('g1', 'Cumpleaños de leo', 'ACEPTADO_PENDIENTE_FIRMA'),
            _grupo('g2', 'Ahorro del barrio', 'EN_MORA'),
            _grupo('g3', 'Viaje', 'ACTIVO'),
          ]),
        );
        await _montar(tester, dio);

        expect(find.text('Cumpleaños de leo'), findsOneWidget);
        expect(find.text('Te falta firmar el reglamento'), findsOneWidget);
        expect(find.text('Ahorro del barrio'), findsOneWidget);
        expect(find.text('Tenés un aporte atrasado'), findsOneWidget);
        expect(find.text('Viaje'), findsNothing);
        expect(find.textContaining('Todavía no estás'), findsNothing);
      },
    );

    testWidgets(
      'H6.S1.M1 carrusel: con tres avisos es horizontal, asoma el siguiente y se llega al último',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [
            _grupo('g1', 'Uno', 'ACEPTADO_PENDIENTE_FIRMA'),
            _grupo('g2', 'Dos', 'EN_MORA'),
            _grupo('g3', 'Tres', 'SUSPENDIDO'),
          ]),
        );
        await _montar(tester, dio);

        final lista = tester.widget<ListView>(find.byType(ListView));
        expect(lista.scrollDirection, Axis.horizontal);
        expect(find.text('Uno'), findsOneWidget);
        expect(find.text('Dos'), findsOneWidget);
        await tester.drag(find.byType(ListView), const Offset(-600, 0));
        await tester.pumpAndSettle();
        expect(find.text('Tres'), findsOneWidget);
      },
    );

    testWidgets('tocar un aviso abre ese grupo', (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/participaciones',
        (s) => s.reply(200, [
          _grupo('g1', 'Cumpleaños de leo', 'ACEPTADO_PENDIENTE_FIRMA'),
        ]),
      );
      await _montar(tester, dio);

      await tester.tap(find.text('Cumpleaños de leo'));
      await asentar(tester);
      expect(find.text('grupo g1'), findsOneWidget);
    });

    testWidgets('límite: con todo al día, una sola línea y nada de la lista', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/participaciones',
        (s) => s.reply(200, [
          _grupo('g1', 'Uno', 'ACTIVO'),
          _grupo('g2', 'Dos', 'ACTIVO'),
        ]),
      );
      _estado(adaptador, 'p-g1');
      _estado(adaptador, 'p-g2');
      await _montar(tester, dio);

      expect(find.text('Estás en 2 grupos · todo al día'), findsOneWidget);
      expect(find.text('Ver mis grupos'), findsOneWidget);
      expect(find.text('Uno'), findsNothing);
    });

    testWidgets(
      'R3-13 correcto: un grupo ACTIVO con cuota por pagar no está «al día»',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(200, [
            _grupo('g1', 'Uno', 'ACTIVO'),
            _grupo('g2', 'Dos', 'ACTIVO'),
          ]),
        );
        _estado(adaptador, 'p-g1', porAportar: '500.00');
        _estado(adaptador, 'p-g2');
        await _montar(tester, dio);

        expect(find.textContaining('todo al día'), findsNothing);
        expect(find.text('Uno'), findsOneWidget);
        expect(find.text('Tenés una cuota por pagar'), findsOneWidget);
        expect(find.text('Dos'), findsNothing);
      },
    );

    testWidgets('R3-13 límite: la deuda manda sobre la cuota por pagar', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/participaciones',
        (s) => s.reply(200, [_grupo('g1', 'Uno', 'ACTIVO')]),
      );
      _estado(
        adaptador,
        'p-g1',
        alDia: false,
        deuda: '50.00',
        porAportar: '500.00',
      );
      await _montar(tester, dio);

      expect(find.text('Con deuda vigente'), findsOneWidget);
      expect(find.text('Tenés una cuota por pagar'), findsNothing);
    });

    testWidgets('R3-13 inválido: sin el estado de aporte no dice «al día»', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/participaciones',
        (s) => s.reply(200, [_grupo('g1', 'Uno', 'ACTIVO')]),
      );
      adaptador.onGet(
        '/aportes/participantes/p-g1/estado',
        (s) => s.reply(503, {'codigo': 'AP-SIS-503', 'trazaId': 't'}),
      );
      await _montar(tester, dio);

      expect(find.textContaining('al día'), findsNothing);
      expect(find.text('Estás en 1 grupo'), findsOneWidget);
    });

    testWidgets('sin grupos: lo dice y ofrece unirse o crear', (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/grupos/participaciones',
        (s) => s.reply(200, <Object>[]),
      );
      await _montar(tester, dio);

      expect(
        find.textContaining('Todavía no estás en ningún pasanaku'),
        findsOneWidget,
      );
      expect(find.text('Unirme a un grupo'), findsOneWidget);
      expect(find.text('Crear un grupo'), findsOneWidget);
    });

    testWidgets(
      'inválido: si falla, ofrece volver a intentar sin romper el inicio',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/grupos/participaciones',
          (s) => s.reply(500, {
            'codigo': 'AP-SIS-500',
            'mensaje': 'No.',
            'trazaId': 't',
          }),
        );
        await _montar(tester, dio);

        expect(find.text('Volver a intentar'), findsOneWidget);
        expect(find.textContaining('Todavía no estás'), findsNothing);
      },
    );
  });
}
