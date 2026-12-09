import 'package:aportaya_diseno/moviles/tour_en_stages.dart';
import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _tour({required bool reducido}) => conTema(
  Builder(
    builder: (context) => MediaQuery(
      data: MediaQuery.of(context).copyWith(disableAnimations: reducido),
      child: const SizedBox(height: 760, child: TourEnStages()),
    ),
  ),
  pantallaEntera: true,
);

Iterable<AnimatedContainer> _puntos(WidgetTester t) => t
    .widgetList<AnimatedContainer>(find.byType(AnimatedContainer))
    .where((c) => c.constraints?.maxHeight == 6);

/// H5.S3.M2 (hallazgo de `review-animations`): el recorrido animaba el ancho de los puntos
/// y el cambio de página con tiempos propios (250 y 320 ms) que ignoraban «reducir movimiento».
void main() {
  testWidgets(
    'correcto: los puntos y la página usan el vocabulario de la casa',
    (t) async {
      await t.pumpWidget(_tour(reducido: false));
      await t.pumpAndSettle();
      expect(_puntos(t), isNotEmpty);
      for (final p in _puntos(t)) {
        expect(p.duration, Movimiento.cambioDeEstado);
      }
      await t.tap(find.text('Siguiente etapa'));
      await t.pump();
      await t.pump(const Duration(milliseconds: 100));
      // A los 100 ms la página sigue en camino: hay dos etapas a la vista.
      expect(find.textContaining('ETAPA'), findsWidgets);
      await t.pumpAndSettle();
      expect(find.textContaining('ETAPA 2'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: con reducir movimiento los puntos no animan y la página salta',
    (t) async {
      await t.pumpWidget(_tour(reducido: true));
      await t.pumpAndSettle();
      for (final p in _puntos(t)) {
        expect(p.duration, Duration.zero);
      }
      await t.tap(find.text('Siguiente etapa'));
      await t.pump();
      await t.pump(const Duration(milliseconds: 16));
      expect(find.textContaining('ETAPA 2'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: «Atrás» en la primera etapa no existe y en la segunda vuelve',
    (t) async {
      await t.pumpWidget(_tour(reducido: true));
      await t.pumpAndSettle();
      expect(find.text('Atrás'), findsNothing);
      await t.tap(find.text('Siguiente etapa'));
      await t.pumpAndSettle();
      await t.tap(find.text('Atrás'));
      await t.pumpAndSettle();
      expect(find.textContaining('ETAPA 1'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: con una sola etapa no hay «Siguiente» y completar avisa una vez',
    (t) async {
      var completadas = 0;
      await t.pumpWidget(
        conTema(
          SizedBox(
            height: 760,
            child: TourEnStages(
              etapas: [TourEnStages.etapasPorDefecto.first],
              onCompletar: () => completadas++,
            ),
          ),
          pantallaEntera: true,
        ),
      );
      await t.pumpAndSettle();
      expect(find.text('Siguiente etapa'), findsNothing);
      await t.tap(find.text('¡Entendido, a jugar!'));
      await t.pumpAndSettle();
      expect(completadas, 1);
    },
  );
}
