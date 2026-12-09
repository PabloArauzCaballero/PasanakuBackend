import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/billetera/checklist_de_inicio.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/mis_grupos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

/// H7.S2.M1: la checklist de Inicio sale de hechos reales (grupos y créditos), se oculta
/// al completarse y no muestra nada mientras no sabe (carga) o no pudo saber (error).
Dinero _bs(String m) => Dinero(monto: m, moneda: DineroMonedaEnum.BOB);

MovimientoBilletera _mov(MovimientoBilleteraSentidoEnum s) =>
    MovimientoBilletera(
      id: '22222222-2222-4222-8222-222222222222',
      sentido: s,
      monto: _bs('10.00'),
      saldoDisponiblePosterior: _bs('10.00'),
      saldoRetenidoPosterior: _bs('0.00'),
      glosa: 'sintético',
      registradoEn: DateTime.utc(2026, 1, 15, 10, 30),
    );

AsyncValue<ListaMovimientosBilletera> _lista(List<MovimientoBilletera> m) =>
    AsyncData(ListaMovimientosBilletera(cuentaId: 'c', movimientos: m));

const _grupo = GrupoMio(grupoId: 'g', participanteId: 'p', estado: 'ACTIVO');

Future<void> _montar(
  WidgetTester t, {
  required AsyncValue<List<GrupoMio>> grupos,
  required AsyncValue<ListaMovimientosBilletera> movimientos,
}) => t.pumpWidget(
  ProviderScope(
    overrides: [
      misGruposProvider.overrideWith(
        (ref) => grupos.when(
          data: (v) => v,
          loading: () => Future<List<GrupoMio>>.delayed(
            const Duration(days: 1),
            () => const [],
          ),
          error: (e, _) => Future<List<GrupoMio>>.error(e),
        ),
      ),
    ],
    child: MaterialApp(
      theme: temaDesde(Tokens.claro, Brightness.light),
      home: Scaffold(
        body: ChecklistDeInicio(cuentaId: 'c', movimientos: movimientos),
      ),
    ),
  ),
);

void main() {
  group('pasosDeActivacion', () {
    List<bool> hechos(bool g, bool e) => pasosDeActivacion(
      tieneGrupos: g,
      entroPlata: e,
      alSumarPlata: () {},
      alUnirse: () {},
    ).map((p) => p.completo).toList();

    test('correcto: persona nueva, los dos pendientes', () {
      expect(hechos(false, false), [false, false]);
    });
    test('límite: uno hecho, otro no; y los dos hechos', () {
      expect(hechos(true, false), [false, true]);
      expect(hechos(true, true), [true, true]);
    });
  });

  group('ChecklistDeInicio', () {
    testWidgets('correcto: persona nueva ve «0 de 2 listos»', (t) async {
      await _montar(t, grupos: const AsyncData([]), movimientos: _lista([]));
      await t.pumpAndSettle();
      expect(find.text('Empezá en dos pasos'), findsOneWidget);
      expect(find.text('0 de 2 listos'), findsOneWidget);
    });

    testWidgets('límite: con un grupo y un crédito se oculta sola', (t) async {
      await _montar(
        t,
        grupos: const AsyncData([_grupo]),
        movimientos: _lista([_mov(MovimientoBilleteraSentidoEnum.CREDITO)]),
      );
      await t.pumpAndSettle();
      expect(find.text('Empezá en dos pasos'), findsNothing);
    });

    testWidgets('límite: solo un débito no cuenta como plata que entró', (
      t,
    ) async {
      await _montar(
        t,
        grupos: const AsyncData([_grupo]),
        movimientos: _lista([_mov(MovimientoBilleteraSentidoEnum.DEBITO)]),
      );
      await t.pumpAndSettle();
      expect(find.text('1 de 2 listos'), findsOneWidget);
    });

    testWidgets(
      'inválido: movimientos cargando o con error, nada (sin tilde falso)',
      (t) async {
        await _montar(
          t,
          grupos: const AsyncData([]),
          movimientos: const AsyncLoading(),
        );
        await t.pumpAndSettle();
        expect(find.text('Empezá en dos pasos'), findsNothing);
        await _montar(
          t,
          grupos: const AsyncData([]),
          movimientos: const AsyncError('x', StackTrace.empty),
        );
        await t.pumpAndSettle();
        expect(find.text('Empezá en dos pasos'), findsNothing);
      },
    );

    testWidgets('inválido: sin saber los grupos (error) tampoco se muestra', (
      t,
    ) async {
      await _montar(
        t,
        grupos: const AsyncError('x', StackTrace.empty),
        movimientos: _lista([]),
      );
      await t.pumpAndSettle();
      expect(find.text('Empezá en dos pasos'), findsNothing);
    });
  });
}
