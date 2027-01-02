import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    as aportes;
import 'package:aportaya_cliente_garantia/aportaya_cliente_garantia.dart'
    as garantia;
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/estado_de_mora.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mi_estado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../goldens/cuotas_de_golden.dart';

const _participante = '11111111-1111-4111-8111-111111111111';
const _usuario = '22222222-2222-4222-8222-222222222222';

/// H6.S2.M1 · la restricción es una alerta CON acción: «Pagar mi cuota» lleva a la cuota
/// abierta que vence primero; sin cuota con id no se inventa ninguna acción. Los datos son
/// dobles sintéticos de los proveedores (la lectura real se prueba en sus propios tests).
void main() {
  Future<void> montar(
    WidgetTester tester, {
    required bool vigente,
    required CuotasDeGolden cuotas,
    bool pagar = true,
  }) async {
    final router = GoRouter(
      routes: [
        GoRoute(
          path: '/',
          builder: (_, _) => const PantallaMiEstado(
            participanteId: _participante,
            usuarioId: _usuario,
          ),
        ),
        GoRoute(
          path: '/pasanaku/obligaciones/:id/aportar',
          builder: (_, s) =>
              Scaffold(body: Text('pagar ${s.pathParameters['id']}')),
        ),
      ],
    );
    addTearDown(router.dispose);
    tester.view.physicalSize = const Size(412, 1800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final overrides = <Override>[
      estadoDelParticipanteProvider(_participante).overrideWith(
        (ref) async => aportes.EstadoDelParticipante(
          alDia: false,
          totalAportado: '0.00',
          deudaVigente: '1240.50',
          porAportar: '4.44',
          obligacionesAbiertas: 1,
          moneda: aportes.EstadoDelParticipanteMonedaEnum.BOB,
        ),
      ),
      obligacionesAbiertasProvider(
        _participante,
      ).overrideWith((ref) => cuotasDeGolden(cuotas)),
      restriccionVigenteProvider(_usuario).overrideWith(
        (ref) async => garantia.RestriccionVigente(
          vigente: vigente,
          pagarLaLevanta: vigente && pagar,
          montoQueLaLevanta: '1240.50',
          moneda: vigente ? garantia.RestriccionVigenteMonedaEnum.BOB : null,
          porMoneda: [
            if (vigente)
              garantia.Dinero(
                monto: '1240.50',
                moneda: garantia.DineroMonedaEnum.BOB,
              ),
          ],
        ),
      ),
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
  }

  testWidgets(
    'correcto: con restricción y cuota abierta, la alerta ofrece pagarla',
    (tester) async {
      await montar(tester, vigente: true, cuotas: CuotasDeGolden.enMora);
      final boton = find.byKey(const ValueKey('restriccion-pagar'));
      expect(boton, findsOneWidget);
      await tester.ensureVisible(boton);
      await tester.tap(boton);
      await tester.pumpAndSettle();
      expect(find.textContaining('pagar '), findsOneWidget);
    },
  );

  testWidgets(
    'límite: con restricción pero sin cuota con id, no se inventa la acción',
    (tester) async {
      await montar(tester, vigente: true, cuotas: CuotasDeGolden.ninguna);
      expect(find.byKey(const ValueKey('restriccion-pagar')), findsNothing);
    },
  );

  testWidgets(
    'límite: si pagar no la levanta, dice lo que se debe sin prometer ni ofrecer pagar',
    (tester) async {
      await montar(
        tester,
        vigente: true,
        cuotas: CuotasDeGolden.enMora,
        pagar: false,
      );
      expect(find.byKey(const ValueKey('restriccion-pagar')), findsNothing);
      expect(find.textContaining('Se levanta pagando'), findsNothing);
      expect(find.textContaining('hacé un reclamo'), findsOneWidget);
    },
  );

  testWidgets('inválido: sin restricción vigente no hay alerta ni acción', (
    tester,
  ) async {
    await montar(tester, vigente: false, cuotas: CuotasDeGolden.enMora);
    expect(find.byKey(const ValueKey('restriccion-pagar')), findsNothing);
  });
}
