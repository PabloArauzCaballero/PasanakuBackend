import 'dart:async';

import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart'
    as aportes;
import 'package:aportaya_cliente_garantia/aportaya_cliente_garantia.dart'
    as garantia;
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/textos_del_aporte.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/estado_de_mora.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/dominio/mis_expedientes.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mi_estado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cuotas_de_golden.dart';

/// R3-27 (REV-3 vuelta 2, Media): en «mi estado», con `aportes` caído al abrir, ni «Volver
/// a intentar» ni deslizar para recargar volvían a pedir la cuota, y «Pagar mi cuota»
/// quedaba apagado. Reproduce la sonda de REV-3 (`rev3_sonda_reintento_cuotas_test.dart`)
/// con aserciones, en los tres niveles del contrato de la lectura (regla 65).
///
/// DOBLE declarado: los proveedores de estado, cuotas y restricción se sobreescriben con
/// datos SINTÉTICOS (`cuotasDeGolden`); no hay `aportes` ni `garantia` reales.
const _p = 'pppppppp-0000-4000-8000-000000000001';
const _u = 'uuuuuuuu-0000-4000-8000-000000000001';

final _aportar = find.byKey(const ValueKey('aportar-cuota'));
final _avisoNoSeLeyo = find.textContaining(TextosDelAporte.noSeLeyo);

aportes.EstadoDelParticipante _estadoEnMora() => aportes.EstadoDelParticipante(
  alDia: false,
  totalAportado: '0.00',
  deudaVigente: '4.44',
  porAportar: '4.44',
  obligacionesAbiertas: 1,
  moneda: aportes.EstadoDelParticipanteMonedaEnum.BOB,
);

class _Lecturas {
  int estado = 0;
  int cuotas = 0;
}

/// Monta «mi estado». [estadoFallaPrimero]: la primera lectura del estado también cae
/// (la sonda de REV-3). [cuotas]: qué devuelve la lectura número `n` de las cuotas.
Future<_Lecturas> _montar(
  WidgetTester tester, {
  required bool estadoFallaPrimero,
  required Future<List<ObligacionAbierta>> Function(int n) cuotas,
}) async {
  final l = _Lecturas();
  await tester.pumpWidget(
    ProviderScope(
      // Como `main.dart`: sin reintento automático; solo reintenta la persona.
      retry: (retryCount, error) => null,
      overrides: [
        misExpedientesProvider.overrideWith((ref) => const []),
        estadoDelParticipanteProvider(_p).overrideWith((ref) {
          l.estado++;
          if (estadoFallaPrimero && l.estado == 1) {
            return Future.error(StateError('caída sintética de aportes'));
          }
          return Future.value(_estadoEnMora());
        }),
        obligacionesAbiertasProvider(_p).overrideWith((ref) {
          l.cuotas++;
          return cuotas(l.cuotas);
        }),
        restriccionVigenteProvider(_u).overrideWith(
          (ref) => Future.value(
            garantia.RestriccionVigente(
              vigente: false,
              montoQueLaLevanta: '0.00',
              moneda: null,
              porMoneda: const [],
            ),
          ),
        ),
      ],
      child: MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: const PantallaMiEstado(
          participanteId: _p,
          usuarioId: _u,
          grupoId: 'g',
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return l;
}

/// La primera lectura cae; las siguientes devuelven una cuota en mora.
Future<List<ObligacionAbierta>> _caeYVuelve(int n) =>
    cuotasDeGolden(n == 1 ? CuotasDeGolden.error : CuotasDeGolden.enMora);

void main() {
  group('R3-27 · correcto: aportes cae y vuelve', () {
    testWidgets('«Volver a intentar» de la pantalla vuelve a pedir la cuota', (
      tester,
    ) async {
      final l = await _montar(
        tester,
        estadoFallaPrimero: true,
        cuotas: _caeYVuelve,
      );
      expect(l.cuotas, 1);
      expect(_avisoNoSeLeyo, findsOneWidget);
      expect(_aportar, findsNothing);

      // Un solo «Volver a intentar» (el del estado): también vuelve a pedir la cuota, así
      // que el acceso al aporte no repite el suyo.
      expect(find.text('Volver a intentar'), findsOneWidget);
      expect(find.byKey(const ValueKey('reintentar-cuota')), findsNothing);
      await tester.tap(find.text('Volver a intentar'));
      await tester.pumpAndSettle();

      expect(l.estado, 2);
      expect(
        l.cuotas,
        2,
        reason: 'el reintento tiene que volver a pedir la cuota',
      );
      expect(_avisoNoSeLeyo, findsNothing);
      expect(_aportar, findsOneWidget);
    });

    testWidgets('deslizar para recargar vuelve a pedir la cuota', (
      tester,
    ) async {
      final l = await _montar(
        tester,
        estadoFallaPrimero: true,
        cuotas: _caeYVuelve,
      );
      expect(_aportar, findsNothing);

      await tester.fling(
        find.byType(CustomScrollView).first,
        const Offset(0, 400),
        1000,
      );
      await tester.pumpAndSettle();

      expect(l.estado, 2);
      expect(l.cuotas, 2, reason: 'recargar tiene que volver a pedir la cuota');
      expect(_avisoNoSeLeyo, findsNothing);
      expect(_aportar, findsOneWidget);
    });
  });

  group('R3-27 · límite', () {
    testWidgets(
      'solo la cuota cae (el estado se leyó): el acceso al aporte ofrece su propio reintento',
      (tester) async {
        final l = await _montar(
          tester,
          estadoFallaPrimero: false,
          cuotas: _caeYVuelve,
        );
        expect(_avisoNoSeLeyo, findsOneWidget);
        // El único «Volver a intentar» de la pantalla es el del acceso al aporte.
        final reintentar = find.byKey(const ValueKey('reintentar-cuota'));
        expect(reintentar, findsOneWidget);

        await tester.tap(reintentar);
        await tester.pumpAndSettle();

        expect(
          l.estado,
          1,
          reason: 'reintentar la cuota no vuelve a pedir el estado',
        );
        expect(l.cuotas, 2);
        expect(_aportar, findsOneWidget);
        expect(reintentar, findsNothing);
      },
    );

    testWidgets(
      'mientras se vuelve a pedir, el botón se ve buscando la cuota',
      (tester) async {
        final pendiente = Completer<List<ObligacionAbierta>>();
        final l = await _montar(
          tester,
          estadoFallaPrimero: false,
          cuotas: (n) =>
              n == 1 ? cuotasDeGolden(CuotasDeGolden.error) : pendiente.future,
        );
        await tester.tap(find.byKey(const ValueKey('reintentar-cuota')));
        await tester.pump();

        expect(l.cuotas, 2);
        expect(find.textContaining(TextosDelAporte.buscando), findsOneWidget);
        expect(_avisoNoSeLeyo, findsNothing);
        expect(find.byKey(const ValueKey('reintentar-cuota')), findsNothing);

        pendiente.complete(await cuotasDeGolden(CuotasDeGolden.enMora));
        await tester.pumpAndSettle();
        expect(_aportar, findsOneWidget);
      },
    );

    testWidgets(
      'al abrir, mientras se lee la cuota, el botón se ve buscándola',
      (tester) async {
        await tester.pumpWidget(
          ProviderScope(
            retry: (retryCount, error) => null,
            overrides: [
              misExpedientesProvider.overrideWith((ref) => const []),
              estadoDelParticipanteProvider(
                _p,
              ).overrideWith((ref) => Future.value(_estadoEnMora())),
              obligacionesAbiertasProvider(
                _p,
              ).overrideWith((ref) => cuotasDeGolden(CuotasDeGolden.cargando)),
              restriccionVigenteProvider(_u).overrideWith(
                (ref) => Future.value(
                  garantia.RestriccionVigente(
                    vigente: false,
                    montoQueLaLevanta: '0.00',
                    moneda: null,
                    porMoneda: const [],
                  ),
                ),
              ),
            ],
            child: MaterialApp(
              theme: temaDesde(Tokens.claro, Brightness.light),
              home: const PantallaMiEstado(participanteId: _p, usuarioId: _u),
            ),
          ),
        );
        await tester.pump();
        await tester.pump();
        expect(find.textContaining(TextosDelAporte.buscando), findsOneWidget);
        expect(_aportar, findsNothing);
      },
    );
  });

  group('R3-27 · inválido', () {
    testWidgets(
      'una cuota que no existe (404) no ofrece reintento: es regla, no caída',
      (tester) async {
        final l = await _montar(
          tester,
          estadoFallaPrimero: false,
          cuotas: (n) => Future.error(const CuotaNoEncontrada()),
        );
        expect(
          find.textContaining(TextosDelAporte.noEncontrada),
          findsOneWidget,
        );
        expect(find.byKey(const ValueKey('reintentar-cuota')), findsNothing);
        expect(_aportar, findsNothing);
        expect(l.cuotas, 1);
      },
    );

    testWidgets(
      'si al reintentar aportes sigue caído, el error vuelve con su reintento',
      (tester) async {
        final l = await _montar(
          tester,
          estadoFallaPrimero: false,
          cuotas: (n) => cuotasDeGolden(CuotasDeGolden.error),
        );
        await tester.tap(find.byKey(const ValueKey('reintentar-cuota')));
        await tester.pumpAndSettle();

        expect(l.cuotas, 2);
        expect(_avisoNoSeLeyo, findsOneWidget);
        expect(find.byKey(const ValueKey('reintentar-cuota')), findsOneWidget);
        expect(_aportar, findsNothing);
      },
    );
  });
}
