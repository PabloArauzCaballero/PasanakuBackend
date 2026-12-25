import 'package:aportaya_diseno/organismos/panel_sorteo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

// H6.S2.M7 · el momento del sorteo: los pasos se descubren uno tras otro, y con
// «reducir movimiento» aparecen juntos. Datos sintéticos.
const _compromiso = (
  nombre: 'Compromiso publicado',
  hash: 'aaaa0000',
  cuando: 'Antes de sortear',
);
const _semilla = (
  nombre: 'Semilla revelada',
  hash: 'bbbb1111',
  cuando: 'Al revelar',
);

double _opacidad(WidgetTester tester, String texto) {
  final f = find.ancestor(
    of: find.text(texto),
    matching: find.byType(FadeTransition),
  );
  return tester.widget<FadeTransition>(f.first).opacity.value;
}

Widget _montar(Widget panel, {bool reducir = false}) => MediaQuery(
  data: MediaQueryData(disableAnimations: reducir),
  child: conTema(panel, pantallaEntera: false),
);

void main() {
  testWidgets('correcto: el compromiso entra primero y la semilla después', (
    tester,
  ) async {
    await tester.pumpWidget(
      _montar(
        const PanelSorteo(
          pasos: [_compromiso, _semilla],
          coincide: null,
          revelar: true,
        ),
      ),
    );
    await tester.pump(const Duration(milliseconds: 120));
    expect(_opacidad(tester, 'Compromiso publicado'), greaterThan(0));
    expect(
      _opacidad(tester, 'Semilla revelada'),
      lessThan(_opacidad(tester, 'Compromiso publicado')),
    );
    await tester.pumpAndSettle();
    expect(_opacidad(tester, 'Compromiso publicado'), 1);
    expect(_opacidad(tester, 'Semilla revelada'), 1);
  });

  testWidgets(
    'límite: un solo paso se revela y sin revelar no hay transición',
    (tester) async {
      await tester.pumpWidget(
        _montar(
          const PanelSorteo(
            pasos: [_compromiso],
            coincide: null,
            revelar: true,
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text('Compromiso publicado'), findsOneWidget);
      expect(_opacidad(tester, 'Compromiso publicado'), 1);

      await tester.pumpWidget(
        _montar(
          const PanelSorteo(pasos: [_compromiso, _semilla], coincide: null),
        ),
      );
      expect(find.text('Semilla revelada'), findsOneWidget);
      expect(
        find.ancestor(
          of: find.text('Semilla revelada'),
          matching: find.byType(FadeTransition),
        ),
        findsNothing,
        reason: 'sin `revelar` el panel no anima',
      );
    },
  );

  testWidgets(
    'inválido: reducir movimiento muestra todo de una; lista vacía no rompe',
    (tester) async {
      await tester.pumpWidget(
        _montar(
          const PanelSorteo(
            pasos: [_compromiso, _semilla],
            coincide: null,
            revelar: true,
          ),
          reducir: true,
        ),
      );
      await tester.pump();
      expect(_opacidad(tester, 'Compromiso publicado'), 1);
      expect(_opacidad(tester, 'Semilla revelada'), 1);

      await tester.pumpWidget(
        _montar(const PanelSorteo(pasos: [], coincide: null, revelar: true)),
      );
      await tester.pumpAndSettle();
      expect(tester.takeException(), isNull);
    },
  );
}
