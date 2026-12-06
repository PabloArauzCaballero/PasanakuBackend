import 'package:aportaya_diseno/organismos/chat/reproductor_de_audio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

void main() {
  testWidgets('se anuncia «Reproducir audio de 0:42» y alterna', (t) async {
    final s = t.ensureSemantics();
    var toques = 0;
    await t.pumpWidget(
      conTema(ReproductorDeAudio(duracion: '0:42', onAlternar: () => toques++)),
    );
    expect(find.byTooltip('Reproducir audio de 0:42'), findsOneWidget);
    expect(find.bySemanticsLabel('Avance 0:00 de 0:42'), findsOneWidget);
    await t.tap(find.byType(IconButton));
    expect(toques, 1);
    s.dispose();
  });

  testWidgets('reproduciendo: pausar y avance visible', (t) async {
    await t.pumpWidget(
      conTema(
        ReproductorDeAudio(
          duracion: '5:00',
          reproduciendo: true,
          avance: 0.5,
          transcurrido: '2:30',
          onAlternar: () {},
        ),
      ),
    );
    expect(find.byTooltip('Pausar audio de 5:00'), findsOneWidget);
    expect(find.text('2:30 / 5:00'), findsOneWidget);
    final barra = t.widget<LinearProgressIndicator>(
      find.byType(LinearProgressIndicator),
    );
    expect(barra.value, 0.5);
  });

  testWidgets('cargando: el botón no responde y el avance es indeterminado', (
    t,
  ) async {
    var toques = 0;
    await t.pumpWidget(
      conTema(
        ReproductorDeAudio(
          duracion: '0:10',
          cargando: true,
          onAlternar: () => toques++,
        ),
      ),
    );
    await t.tap(find.byType(IconButton), warnIfMissed: false);
    expect(toques, 0);
    expect(
      t
          .widget<LinearProgressIndicator>(find.byType(LinearProgressIndicator))
          .value,
      isNull,
    );
  });
}
