import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:aportaya_diseno/moleculas/opcion_seleccionable.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-16: con teclado, lo enfocado se ve con un anillo de `Borde.foco` en `t.accent`.
double _anchoDeLaOpcion(WidgetTester t) {
  final material = find.ancestor(
    of: find.byType(InkWell),
    matching: find.byType(Material),
  );
  final forma = t.widget<Material>(material.first).shape;
  return (forma! as RoundedRectangleBorder).side.width;
}

double? _anchoDelCirculo(WidgetTester t) {
  final caja = find.descendant(
    of: find.byType(InkWell),
    matching: find.byType(DecoratedBox),
  );
  final decoracion = t.widget<DecoratedBox>(caja.first).decoration;
  final borde = (decoracion as BoxDecoration).border as Border?;
  return borde?.top.width;
}

void main() {
  testWidgets('la opción enfocada con Tab lleva el anillo', (t) async {
    await t.pumpWidget(
      conTema(
        OpcionSeleccionable(titulo: 'Semanal', elegida: false, onTap: () {}),
      ),
    );
    expect(_anchoDeLaOpcion(t), isNot(Borde.foco));

    await t.sendKeyEvent(LogicalKeyboardKey.tab);
    await t.pump();
    expect(_anchoDeLaOpcion(t), Borde.foco);
  });

  testWidgets('la acción de la billetera enfocada con Tab lleva el anillo', (
    t,
  ) async {
    await t.pumpWidget(
      conTema(
        AccionesRapidas(
          acciones: [(texto: 'Aportar', icono: Icons.add, onTap: () {})],
        ),
      ),
    );
    expect(_anchoDelCirculo(t), isNot(Borde.foco));

    await t.sendKeyEvent(LogicalKeyboardKey.tab);
    await t.pump();
    expect(_anchoDelCirculo(t), Borde.foco);
  });
}
