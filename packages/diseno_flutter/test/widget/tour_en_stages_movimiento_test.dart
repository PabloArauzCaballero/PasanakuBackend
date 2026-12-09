import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/moviles/tour_en_stages.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H5.S3.M2 (auditoría `review-animations`): los puntos del tour llevaban 250 ms literales y
/// no respetaban «reducir movimiento». Ahora salen del sistema de movimiento.
void main() {
  Future<List<Duration>> duracionesDeLosPuntos(
    WidgetTester t, {
    required bool reducido,
  }) async {
    await t.pumpWidget(
      MediaQuery(
        data: MediaQueryData(disableAnimations: reducido),
        child: conTema(const TourEnStages(), pantallaEntera: true),
      ),
    );
    await t.pump();
    return t
        .widgetList<AnimatedContainer>(find.byType(AnimatedContainer))
        .where((c) => c.constraints?.maxHeight == 6)
        .map((c) => c.duration)
        .toList();
  }

  testWidgets('correcto: con movimiento normal los puntos usan el token', (
    t,
  ) async {
    final d = await duracionesDeLosPuntos(t, reducido: false);
    expect(d, isNotEmpty);
    expect(d.toSet(), {Movimiento.cambioDeEstado});
  });

  testWidgets('límite: con reducir movimiento el punto cambia de una vez', (
    t,
  ) async {
    final d = await duracionesDeLosPuntos(t, reducido: true);
    expect(d, isNotEmpty);
    expect(d.toSet(), {Duration.zero});
  });

  testWidgets('inválido: sin etapas no hay puntos ni excepción', (t) async {
    await t.pumpWidget(
      conTema(const TourEnStages(etapas: []), pantallaEntera: true),
    );
    expect(t.takeException(), isNull);
  });
}
