import 'package:aportaya_diseno/atomos/textura_de_ruido.dart';
import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _tarjeta = EncabezadoDeSaldo(
  etiqueta: 'Disponible',
  monto: '1240.00',
  moneda: 'BOB',
);

Finder get _brillo => find.byKey(const ValueKey('brillo-al-tocar'));

/// H4.S2.M2: el grano fino y el brillo que sigue al dedo en la tarjeta héroe.
/// Los tres niveles: correcto (toque), límite (soltar, mover, borde) e inválido
/// (cancelación del gesto, movimiento reducido).
void main() {
  group('grano', () {
    test('correcto: la misma semilla da los mismos puntos', () {
      expect(PintorDeRuido.unitarios(50), PintorDeRuido.unitarios(50));
      expect(PintorDeRuido.unitarios(50), hasLength(50));
    });

    test('límite: cero puntos no rompe y todos caen dentro de 0..1', () {
      expect(PintorDeRuido.unitarios(0), isEmpty);
      for (final u in PintorDeRuido.unitarios(300)) {
        expect(u.dx, inInclusiveRange(0, 1));
        expect(u.dy, inInclusiveRange(0, 1));
      }
    });

    testWidgets('la textura es decoración: sin semántica ni toques', (
      tester,
    ) async {
      final semantica = tester.ensureSemantics();
      await tester.pumpWidget(conTema(_tarjeta));
      expect(find.byType(TexturaDeRuido), findsOneWidget);
      expect(find.bySemanticsLabel(RegExp('textura|ruido')), findsNothing);
      semantica.dispose();
    });
  });

  group('brillo al tocar', () {
    testWidgets('correcto: aparece donde se toca y se apaga al soltar', (
      tester,
    ) async {
      await tester.pumpWidget(conTema(_tarjeta));
      expect(_brillo, findsNothing);
      final dedo = await tester.startGesture(
        tester.getCenter(find.byType(EncabezadoDeSaldo)),
      );
      await tester.pump(const Duration(milliseconds: 150));
      expect(_brillo, findsOneWidget);
      expect(
        tester
            .widget<AnimatedOpacity>(find.byType(AnimatedOpacity).last)
            .opacity,
        1,
      );
      await dedo.up();
      await tester.pump(const Duration(milliseconds: 150));
      expect(
        tester
            .widget<AnimatedOpacity>(find.byType(AnimatedOpacity).last)
            .opacity,
        0,
      );
    });

    testWidgets('límite: sigue al dedo y el ojo sigue funcionando', (
      tester,
    ) async {
      await tester.pumpWidget(conTema(_tarjeta));
      final dedo = await tester.startGesture(const Offset(30, 90));
      await dedo.moveTo(const Offset(300, 120));
      await tester.pump();
      expect(_brillo, findsOneWidget);
      await dedo.up();
      await tester.pumpAndSettle();
      // El brillo no se come el toque: el botón de ocultar responde.
      await tester.tap(find.byTooltip('Ocultar saldo'));
      await tester.pumpAndSettle();
      expect(find.byTooltip('Mostrar saldo'), findsOneWidget);
    });

    testWidgets('inválido: un gesto cancelado apaga el brillo', (tester) async {
      await tester.pumpWidget(conTema(_tarjeta));
      final dedo = await tester.startGesture(const Offset(60, 100));
      await tester.pump();
      await dedo.cancel();
      await tester.pump(const Duration(milliseconds: 150));
      expect(
        tester
            .widget<AnimatedOpacity>(find.byType(AnimatedOpacity).last)
            .opacity,
        0,
      );
    });

    testWidgets('con reducir movimiento no hay brillo', (tester) async {
      await tester.pumpWidget(
        conTema(
          Builder(
            builder: (context) => MediaQuery(
              data: MediaQuery.of(context).copyWith(disableAnimations: true),
              child: _tarjeta,
            ),
          ),
        ),
      );
      final dedo = await tester.startGesture(const Offset(60, 100));
      await tester.pump(const Duration(milliseconds: 150));
      expect(_brillo, findsNothing);
      await dedo.up();
    });
  });
}
