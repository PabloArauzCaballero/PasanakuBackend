import 'package:aportaya_diseno/atomos/barra_de_puntos.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H6.S3.M2: el punto actual del tour se ensancha con el resorte de la interfaz.
void main() {
  Widget barra(int actual, {bool reducir = false}) => MediaQuery(
    data: MediaQueryData(disableAnimations: reducir),
    child: conTema(BarraDePuntos(total: 4, actual: actual)),
  );

  double ancho(WidgetTester t, int i) =>
      t.getSize(find.byType(AnimatedContainer).at(i)).width;

  testWidgets(
    'correcto: al avanzar, el nuevo punto crece con resorte y se asienta',
    (t) async {
      await t.pumpWidget(barra(0));
      expect(ancho(t, 0), Espacio.s5);
      expect(ancho(t, 1), Espacio.s2);
      await t.pumpWidget(barra(1));
      // A un tercio de la duración el resorte crítico ya recorrió más de un tercio
      // del camino (una curva lineal no): es lo que distingue resorte de lineal.
      await t.pump(Movimiento.pagina ~/ 3);
      final avance = (ancho(t, 1) - Espacio.s2) / (Espacio.s5 - Espacio.s2);
      expect(avance, greaterThan(0.5));
      await t.pumpAndSettle();
      expect(ancho(t, 1), Espacio.s5);
      expect(ancho(t, 0), Espacio.s2);
    },
  );

  testWidgets('límite: con reducir movimiento el cambio es instantáneo', (
    t,
  ) async {
    await t.pumpWidget(barra(0, reducir: true));
    await t.pumpWidget(barra(2, reducir: true));
    await t.pump();
    expect(ancho(t, 2), Espacio.s5);
    expect(ancho(t, 0), Espacio.s2);
  });

  testWidgets(
    'inválido: un índice fuera de rango no deja ningún punto ensanchado ni falla',
    (t) async {
      await t.pumpWidget(barra(9));
      await t.pumpAndSettle();
      for (var i = 0; i < 4; i += 1) {
        expect(ancho(t, i), Espacio.s2);
      }
      expect(t.takeException(), isNull);
    },
  );
}
