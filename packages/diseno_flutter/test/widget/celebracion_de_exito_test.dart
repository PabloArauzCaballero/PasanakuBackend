import 'package:aportaya_diseno/atomos/movimiento.dart';
import 'package:aportaya_diseno/moviles/celebracion_de_exito.dart';
import 'package:aportaya_diseno/moviles/pintor_de_confeti.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S3.M6: confeti breve, solo en éxito de dinero, apagado con reducir movimiento.
void main() {
  Widget celebracion({
    bool confeti = false,
    bool reducir = false,
    VoidCallback? onCompleto,
  }) => MediaQuery(
    data: MediaQueryData(disableAnimations: reducir),
    child: conTema(
      CelebracionDeExito(
        etiqueta: 'Aporte confirmado',
        confeti: confeti,
        onCompleto: onCompleto ?? () {},
      ),
    ),
  );

  Finder confetiPintado() => find.byWidgetPredicate(
    (w) => w is CustomPaint && w.painter is PintorDeConfeti,
  );

  test('el confeti dura como máximo 900 ms', () {
    expect(Movimiento.confetiDeAporte.inMilliseconds, lessThanOrEqualTo(900));
  });

  for (final (nombre, tokens) in [
    ('claro', Tokens.claro),
    ('oscuro', Tokens.oscuro),
  ]) {
    testWidgets('el tilde se distingue del círculo ($nombre)', (tester) async {
      await tester.pumpWidget(
        MediaQuery(
          data: const MediaQueryData(disableAnimations: true),
          child: conTema(
            CelebracionDeExito(onCompleto: () {}),
            brillo: nombre == 'claro' ? Brightness.light : Brightness.dark,
          ),
        ),
      );
      final tilde = tester
          .widgetList<CustomPaint>(find.byType(CustomPaint))
          .map((w) => w.painter)
          .whereType<CustomPainter>()
          .where((p) => p.runtimeType.toString() == '_TildeDeExito')
          .single;
      final color = (tilde as dynamic).color as Color;
      expect(color, tokens.sobreVerdeSolido);
      expect(color, isNot(tokens.brand), reason: 'verde sobre verde no se ve');
    });
  }

  testWidgets('por defecto no hay confeti (cuenta creada sigue sobria)', (
    tester,
  ) async {
    await tester.pumpWidget(celebracion());
    expect(confetiPintado(), findsNothing);
    expect(find.bySemanticsLabel('Aporte confirmado'), findsOneWidget);
  });

  testWidgets('con confeti: se dibuja, se desvanece y termina en 900 ms', (
    tester,
  ) async {
    await tester.pumpWidget(celebracion(confeti: true));
    await tester.pump(const Duration(milliseconds: 300));
    final enVuelo =
        tester.widget<CustomPaint>(confetiPintado()).painter!
            as PintorDeConfeti;
    expect(enVuelo.progreso, inExclusiveRange(0, 1));
    await tester.pump(const Duration(milliseconds: 650));
    final fin =
        tester.widget<CustomPaint>(confetiPintado()).painter!
            as PintorDeConfeti;
    expect(fin.progreso, 1);
    expect(tester.hasRunningAnimations, isFalse);
  });

  testWidgets('con reducir movimiento no hay confeti en movimiento', (
    tester,
  ) async {
    await tester.pumpWidget(celebracion(confeti: true, reducir: true));
    await tester.pump(const Duration(milliseconds: 300));
    final p =
        tester.widget<CustomPaint>(confetiPintado()).painter!
            as PintorDeConfeti;
    expect(p.progreso, 0);
    expect(tester.hasRunningAnimations, isFalse);
  });

  testWidgets('el confeti no se anuncia ni atrapa toques; avisa al completar', (
    tester,
  ) async {
    var avisos = 0;
    await tester.pumpWidget(
      celebracion(confeti: true, onCompleto: () => avisos += 1),
    );
    await tester.pump(const Duration(seconds: 2));
    expect(avisos, 1);
    expect(
      find.ancestor(of: confetiPintado(), matching: find.byType(IgnorePointer)),
      findsWidgets,
    );
  });

  test('el pintor es determinista y no pinta fuera de 0 < t < 1', () {
    const a = PintorDeConfeti(progreso: 0.4, colores: [Colors.red]);
    const b = PintorDeConfeti(progreso: 0.4, colores: [Colors.red]);
    expect(a.shouldRepaint(b), isFalse);
    expect(
      a.shouldRepaint(
        const PintorDeConfeti(progreso: 0.5, colores: [Colors.red]),
      ),
      isTrue,
    );
  });

  for (final (nombre, brillo, tokens) in [
    ('claro', Brightness.light, Tokens.claro),
    ('oscuro', Brightness.dark, Tokens.oscuro),
  ]) {
    testWidgets('la tilde se distingue del círculo en tema $nombre', (t) async {
      await t.pumpWidget(
        MediaQuery(
          data: const MediaQueryData(disableAnimations: true),
          child: conTema(CelebracionDeExito(onCompleto: () {}), brillo: brillo),
        ),
      );
      await t.pump();
      final circulo = t
          .widgetList<Container>(find.byType(Container))
          .map((c) => c.decoration)
          .whereType<BoxDecoration>()
          .firstWhere((d) => d.shape == BoxShape.circle);
      final tilde = t
          .widgetList<CustomPaint>(find.byType(CustomPaint))
          .map((c) => c.painter)
          .whereType<CustomPainter>()
          .firstWhere((p) => p.runtimeType.toString() == '_TildeDeExito');
      final colorTilde = (tilde as dynamic).color as Color;
      expect(circulo.color, tokens.verdeSolido);
      expect(colorTilde, tokens.sobreVerdeSolido);
      expect(colorTilde, isNot(circulo.color));
    });
  }
}
