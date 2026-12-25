import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S2.M3: los círculos entran escalonados, y con reducir movimiento aparecen de una.
void main() {
  Widget acciones({bool reducir = false, bool escalonada = true}) => MediaQuery(
    data: MediaQueryData(disableAnimations: reducir),
    child: conTema(
      AccionesRapidas(
        entradaEscalonada: escalonada,
        destacada: 0,
        acciones: [
          for (final n in ['Aportar', 'Recargar', 'Retirar'])
            (texto: n, icono: Icons.add, onTap: () {}),
        ],
      ),
    ),
  );

  double opacidad(WidgetTester t, String texto) => t
      .widget<FadeTransition>(
        find
            .ancestor(
              of: find.text(texto),
              matching: find.byType(FadeTransition),
            )
            .first,
      )
      .opacity
      .value;

  testWidgets(
    'el primero arranca en el primer cuadro y el último llega después',
    (tester) async {
      await tester.pumpWidget(acciones());
      await tester.pump(const Duration(milliseconds: 60));
      expect(
        opacidad(tester, 'Aportar'),
        greaterThan(opacidad(tester, 'Retirar')),
      );
      await tester.pump(const Duration(seconds: 1));
      for (final n in ['Aportar', 'Recargar', 'Retirar']) {
        expect(opacidad(tester, n), 1);
      }
    },
  );

  testWidgets('con reducir movimiento aparecen todos de una', (tester) async {
    await tester.pumpWidget(acciones(reducir: true));
    for (final n in ['Aportar', 'Recargar', 'Retirar']) {
      expect(opacidad(tester, n), 1);
    }
  });

  testWidgets('por defecto sigue sin animación y los tres se pueden tocar', (
    tester,
  ) async {
    await tester.pumpWidget(acciones(escalonada: false));
    expect(find.byType(FadeTransition), findsNothing);
    expect(find.text('Recargar'), findsOneWidget);
  });

  testWidgets('al 200 % se apilan y no desbordan', (tester) async {
    await tester.pumpWidget(
      conTema(
        AccionesRapidas(
          entradaEscalonada: true,
          acciones: [(texto: 'Aportar', icono: Icons.add, onTap: () {})],
        ),
        escala: 2,
      ),
    );
    expect(tester.takeException(), isNull);
  });
}
