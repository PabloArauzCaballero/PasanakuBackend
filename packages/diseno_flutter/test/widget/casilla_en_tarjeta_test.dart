import 'package:aportaya_diseno/atomos/casilla.dart';
import 'package:aportaya_diseno/atomos/grupo_radio.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Dentro de una `Tarjeta` (fondo propio) la tinta del toque de `Casilla` y `GrupoRadio`
/// quedaba tapada: Flutter lo afirma en debug («ListTile background color or ink
/// splashes may be invisible») y rompía las pantallas de retiro y verificación profunda
/// en los tests (EJEC-3z2, hallado con el test de texto 200 %).
void main() {
  testWidgets('Casilla dentro de una Tarjeta: sin aserción de tinta tapada', (
    t,
  ) async {
    var valor = false;
    await t.pumpWidget(
      conTema(
        Tarjeta(
          child: StatefulBuilder(
            builder: (context, set) => Casilla(
              etiqueta: 'Acepto',
              valor: valor,
              onChanged: (v) => set(() => valor = v),
            ),
          ),
        ),
      ),
    );
    expect(t.takeException(), isNull);
    await t.tap(find.text('Acepto'));
    await t.pump();
    expect(valor, isTrue);
  });

  testWidgets(
    'GrupoRadio dentro de una Tarjeta: sin aserción de tinta tapada',
    (t) async {
      bool? valor;
      await t.pumpWidget(
        conTema(
          Tarjeta(
            child: StatefulBuilder(
              builder: (context, set) => GrupoRadio<bool>(
                opciones: const {false: 'No', true: 'Sí'},
                valor: valor,
                onChanged: (v) => set(() => valor = v),
              ),
            ),
          ),
        ),
      );
      expect(t.takeException(), isNull);
      await t.tap(find.text('Sí'));
      await t.pump();
      expect(valor, isTrue);
    },
  );
}
