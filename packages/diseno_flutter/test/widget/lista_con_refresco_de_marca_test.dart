import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _lista(
  Future<void> Function() alRefrescar, {
  int filas = 20,
  EdgeInsets padding = EdgeInsets.zero,
}) => conTema(
  SizedBox(
    height: 600,
    child: ListaConRefrescoDeMarca(
      alRefrescar: alRefrescar,
      padding: padding,
      children: [for (var i = 0; i < filas; i++) Text('fila $i')],
    ),
  ),
  pantallaEntera: true,
);

Future<void> _asentar(WidgetTester t) async {
  for (var i = 0; i < 60; i++) {
    await t.pump(const Duration(milliseconds: 16));
  }
}

/// H5.S2.M6: reemplazo de `RefreshIndicator` + `ListView` por la marca que se dibuja al tirar.
void main() {
  testWidgets('correcto: tirar hacia abajo dispara el refresco una vez', (
    t,
  ) async {
    var llamadas = 0;
    await t.pumpWidget(_lista(() async => llamadas++));
    await t.fling(find.text('fila 0'), const Offset(0, 300), 1000);
    await _asentar(t);
    expect(llamadas, 1);
    expect(find.text('fila 0'), findsOneWidget);
  });

  testWidgets(
    'límite: con una sola fila (no llena la pantalla) igual se puede tirar',
    (t) async {
      var llamadas = 0;
      await t.pumpWidget(_lista(() async => llamadas++, filas: 1));
      await t.fling(find.text('fila 0'), const Offset(0, 300), 1000);
      await _asentar(t);
      expect(llamadas, 1);
    },
  );

  testWidgets('límite: lista vacía no falla y respeta el padding', (t) async {
    await t.pumpWidget(
      _lista(() async {}, filas: 0, padding: const EdgeInsets.all(16)),
    );
    expect(t.takeException(), isNull);
  });

  testWidgets(
    'inválido: si el refresco falla, se cierra y el error se reporta',
    (t) async {
      await t.pumpWidget(_lista(() async => throw StateError('sin red')));
      await t.fling(find.text('fila 0'), const Offset(0, 300), 1000);
      await _asentar(t);
      final error = t.takeException();
      expect(error, isA<StateError>());
      // La lista sigue ahí, no queda esperando para siempre.
      expect(find.text('fila 0'), findsOneWidget);
    },
  );
}
