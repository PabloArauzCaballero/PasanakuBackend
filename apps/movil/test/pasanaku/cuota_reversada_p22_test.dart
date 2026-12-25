import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/acceso_al_aporte.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_simuladas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// P-22 (Pablo, 2026-12-02): una cuota PAGADA cuyo aporte se reversa vuelve a PENDIENTE, o a
/// EN_MORA si ya venció. EJEC-8 lo implementa en `aportes` (rama
/// `claude/mvp-ejec8-apertura-periodo`); el contrato no cambia de forma (mismos estados), así
/// que la app se prueba contra el DOBLE declarado del puerto (regla 65) en tres niveles. Datos
/// SINTÉTICOS.
const _participante = 'd8d1380c-0000-4000-8000-000000000001';

Future<List<String>> _montar(
  WidgetTester tester,
  Widget hijo,
  Dio dio, {
  List<Override> extra = const [],
}) async {
  tester.view.physicalSize = const Size(390, 900);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final visitadas = <String>[];
  final enrutador = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (c, s) => Scaffold(body: hijo),
      ),
      GoRoute(
        path: '/pasanaku/obligaciones/:id/aportar',
        builder: (c, s) {
          visitadas.add(s.uri.toString());
          return const Scaffold(body: Text('destino'));
        },
      ),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        ...extra,
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  await asentar(tester);
  return visitadas;
}

void main() {
  testWidgets(
    'correcto: reversada antes de vencer vuelve a «Aportar · vence el»',
    (tester) async {
      final (:dio, adaptador: _) = dioSimulado();
      final visitadas = await _montar(
        tester,
        const AccesoAlAporte(participanteId: _participante),
        dio,
        extra: [
          puertoDeObligacionesProvider.overrideWithValue(
            ObligacionesSimuladas(EscenarioDeObligaciones.reversadaPendiente),
          ),
        ],
      );
      expect(
        find.text('Aportar Bs 500,00 · vence el 5 dic 2026'),
        findsOneWidget,
      );
      expect(find.textContaining('Ya pagaste'), findsNothing);
      await tester.tap(find.byKey(const ValueKey('aportar-cuota')));
      await tester.pumpAndSettle();
      expect(visitadas, [
        '/pasanaku/obligaciones/$obligacionSintetica/aportar',
      ]);
    },
  );

  testWidgets(
    'límite: reversada después de vencer (EN_MORA) dice «venció» y se puede pagar',
    (tester) async {
      final (:dio, adaptador: _) = dioSimulado();
      await _montar(
        tester,
        const AccesoAlAporte(participanteId: _participante),
        dio,
        extra: [
          puertoDeObligacionesProvider.overrideWithValue(
            ObligacionesSimuladas(EscenarioDeObligaciones.reversadaEnMora),
          ),
        ],
      );
      expect(
        find.text('Aportar Bs 500,00 · venció el 5 nov 2026'),
        findsOneWidget,
      );
      expect(
        find.text('Esta cuota ya venció y todavía se puede pagar.'),
        findsOneWidget,
      );
      expect(find.textContaining('queda vencida'), findsNothing);
      final b = tester.widget<Boton>(find.byType(Boton));
      expect(b.onPressed, isNotNull);
    },
  );

  testWidgets(
    'inválido: EN_MORA sin `pendiente` no inventa monto ni deja pagar',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/aportes/participantes/$_participante/obligaciones-abiertas',
        (s) => s.reply(200, {
          'items': [
            {
              'obligacionId': obligacionSintetica,
              'grupoId': '00000000-0000-4000-8000-0000000000f1',
              'periodoId': '00000000-0000-4000-8000-0000000000e1',
              'tipo': 'APORTE_PERIODICO',
              'estado': 'EN_MORA',
              'vence': '2026-11-05',
            },
          ],
        }),
        queryParameters: {'limite': 20},
      );
      await _montar(
        tester,
        const AccesoAlAporte(participanteId: _participante),
        dio,
      );
      expect(find.textContaining('Bs'), findsNothing);
      expect(find.textContaining('venció el'), findsNothing);
      final aportar = tester
          .widgetList<Boton>(find.byType(Boton))
          .where((b) => b.texto.startsWith('Aportar'));
      expect(aportar.every((b) => b.onPressed == null), isTrue);
    },
  );
}
