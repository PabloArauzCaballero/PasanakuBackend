import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-14 (H12.S3.M4): con el texto en su tamaño el pie queda fijo abajo; con más de
/// 1,3× entra al final del desplazamiento. Tres niveles: 1,0× (correcto: fijo), 1,3×
/// exacto (límite: sigue fijo) y 2,0× (agrandado: dentro del desplazamiento).
const _pie = Key('pie');

Widget _pantalla() => Scaffold(
  body: CuerpoConPie(
    relleno: const EdgeInsets.all(16),
    cuerpo: [for (var i = 0; i < 30; i++) Text('Renglón $i')],
    pie: const SizedBox(key: _pie, height: 120, child: Text('Acción')),
  ),
);

// `skipOffstage: false`: al 200 % el pie está al final, fuera de la vista.
bool _pieEnElDesplazamiento(WidgetTester t) => find
    .descendant(
      of: find.byType(Scrollable),
      matching: find.byKey(_pie, skipOffstage: false),
      skipOffstage: false,
    )
    .evaluate()
    .isNotEmpty;

Future<void> _montar(WidgetTester t, double escala) async {
  t.view.devicePixelRatio = 1;
  t.view.physicalSize = const Size(360, 800);
  addTearDown(t.view.reset);
  await t.pumpWidget(
    conTema(_pantalla(), escala: escala, pantallaEntera: true),
  );
}

void main() {
  testWidgets('al 100 % el pie queda fijo abajo, fuera del desplazamiento', (
    t,
  ) async {
    await _montar(t, 1);
    expect(_pieEnElDesplazamiento(t), isFalse);
    expect(t.getBottomLeft(find.byKey(_pie)).dy, 800);
  });

  testWidgets('al 130 % exacto el pie sigue fijo (el umbral es «más de»)', (
    t,
  ) async {
    await _montar(t, CuerpoConPie.escalaDePieDesplazable);
    expect(_pieEnElDesplazamiento(t), isFalse);
    expect(t.getBottomLeft(find.byKey(_pie)).dy, 800);
  });

  testWidgets('al 200 % el pie entra al final del desplazamiento', (t) async {
    await _montar(t, 2);
    expect(_pieEnElDesplazamiento(t), isTrue);
    // Arriba no se ve: no le roba lugar al cuerpo.
    expect(find.byKey(_pie).hitTestable(), findsNothing);
    await t.drag(find.byType(Scrollable).first, const Offset(0, -20000));
    await t.pumpAndSettle();
    expect(find.byKey(_pie).hitTestable(), findsOneWidget);
    expect(t.takeException(), isNull);
  });

  for (final escala in [1.0, 2.0]) {
    testWidgets('al ${(escala * 100).round()} % lo escrito arriba sigue al '
        'volver de bajar hasta el pie (95.3.3)', (t) async {
      t.view.devicePixelRatio = 1;
      t.view.physicalSize = const Size(360, 800);
      addTearDown(t.view.reset);
      await t.pumpWidget(
        conTema(
          Scaffold(
            body: CuerpoConPie(
              cuerpo: [
                const TextField(key: Key('campo')),
                for (var i = 0; i < 40; i++) Text('Renglón $i'),
              ],
              pie: const SizedBox(
                key: _pie,
                height: 120,
                child: Text('Acción'),
              ),
            ),
          ),
          escala: escala,
          pantallaEntera: true,
        ),
      );
      await t.enterText(find.byKey(const Key('campo')), 'Bs 150');
      FocusManager.instance.primaryFocus?.unfocus();
      await t.pump();
      final lista = find.byType(Scrollable).first;
      await t.drag(lista, const Offset(0, -20000));
      await t.pumpAndSettle();
      expect(find.byKey(_pie).hitTestable(), findsOneWidget);
      await t.drag(lista, const Offset(0, 20000));
      await t.pumpAndSettle();
      expect(find.text('Bs 150'), findsOneWidget);
    });
  }
}
