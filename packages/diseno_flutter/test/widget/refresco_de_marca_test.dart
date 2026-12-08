import 'dart:async';

import 'package:aportaya_diseno/moviles/refresco_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _lista(Future<void> Function() alRefrescar, {bool reducido = false}) =>
    conTema(
      Builder(
        builder: (context) => MediaQuery(
          data: MediaQuery.of(context).copyWith(disableAnimations: reducido),
          child: SizedBox(
            height: 600,
            child: CustomScrollView(
              physics: const AlwaysScrollableScrollPhysics(
                parent: BouncingScrollPhysics(),
              ),
              slivers: [
                RefrescoDeMarca(alRefrescar: alRefrescar),
                SliverList.list(
                  children: [for (var i = 0; i < 20; i++) Text('fila $i')],
                ),
              ],
            ),
          ),
        ),
      ),
      pantallaEntera: true,
    );

/// Avanza cuadro a cuadro: el estado del refresco cambia de a un cuadro por vez.
Future<void> _asentar(WidgetTester t) async {
  for (var i = 0; i < 60; i++) {
    await t.pump(const Duration(milliseconds: 16));
  }
}

bool _gira(WidgetTester t) => t
    .widgetList<RotationTransition>(find.byType(RotationTransition))
    .any(
      (r) => r.turns.value != 0 || (r.turns as AnimationController).isAnimating,
    );

void main() {
  group('avanceDeTiron (H5.S2.M6)', () {
    test('correcto: proporcional a lo tirado', () {
      expect(avanceDeTiron(40, 80), 0.5);
    });
    test('límite: 0 al empezar y 1 al llegar o pasarse del umbral', () {
      expect(avanceDeTiron(0, 80), 0);
      expect(avanceDeTiron(80, 80), 1);
      expect(avanceDeTiron(300, 80), 1);
    });
    test('inválido: umbral cero, negativo o NaN no divide ni explota', () {
      expect(avanceDeTiron(10, 0), 0);
      expect(avanceDeTiron(10, -5), 0);
      expect(avanceDeTiron(double.nan, 80), 0);
      expect(avanceDeTiron(-20, 80), 0);
    });
  });

  group('RefrescoDeMarca (H5.S2.M6)', () {
    testWidgets('correcto: tirar pasado el umbral llama a alRefrescar y gira', (
      t,
    ) async {
      final semantica = t.ensureSemantics();

      final espera = Completer<void>();
      var llamadas = 0;
      await t.pumpWidget(
        _lista(() {
          llamadas++;
          return espera.future;
        }),
      );
      await t.fling(find.text('fila 0'), const Offset(0, 300), 1000);
      await _asentar(t);
      expect(llamadas, 1);
      expect(find.bySemanticsLabel('Actualizando'), findsOneWidget);
      expect(_gira(t), isTrue);
      espera.complete();
      await t.pumpAndSettle();
      expect(find.bySemanticsLabel('Actualizando'), findsNothing);
      semantica.dispose();
    });

    testWidgets('límite: un tirón corto no dispara el refresco', (t) async {
      var llamadas = 0;
      await t.pumpWidget(
        _lista(() async {
          llamadas++;
        }),
      );
      await t.drag(find.text('fila 0'), const Offset(0, 20));
      await t.pumpAndSettle();
      expect(llamadas, 0);
    });

    testWidgets('límite: con reducir movimiento la marca no gira', (t) async {
      final semantica = t.ensureSemantics();

      final espera = Completer<void>();
      await t.pumpWidget(_lista(() => espera.future, reducido: true));
      await t.fling(find.text('fila 0'), const Offset(0, 300), 1000);
      await _asentar(t);
      expect(find.bySemanticsLabel('Actualizando'), findsOneWidget);
      expect(_gira(t), isFalse);
      espera.complete();
      await t.pumpAndSettle();
      semantica.dispose();
    });

    testWidgets('inválido: si alRefrescar falla, la marca no queda girando', (
      t,
    ) async {
      final semantica = t.ensureSemantics();

      await t.pumpWidget(_lista(() async => throw StateError('sin red')));
      await t.fling(find.text('fila 0'), const Offset(0, 300), 1000);
      await _asentar(t);
      await t.pumpAndSettle();
      expect(find.bySemanticsLabel('Actualizando'), findsNothing);
      expect(t.takeException(), isA<StateError>());
      semantica.dispose();
    });
  });
}
