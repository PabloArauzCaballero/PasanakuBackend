import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// REV-C R-C-02 y R-C-09: con el botón del medio, la barra de la app (cuatro destinos:
/// Inicio · Grupos · [QR] · Tienda · Perfil) deja el QR en el centro exacto y ningún destino
/// por debajo del área táctil mínima (`Tactil.minimo` = 48), ni siquiera a 320 px.
({String texto, IconData icono, IconData iconoActivo, int novedades}) _d(
  String texto,
) => (
  texto: texto,
  icono: Icons.circle,
  iconoActivo: Icons.circle,
  novedades: 0,
);

const _destinos = ['Inicio', 'Grupos', 'Tienda', 'Perfil'];

Future<void> _montar(WidgetTester tester, double ancho) async {
  tester.view.physicalSize = Size(ancho, 800);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  await tester.pumpWidget(
    conTema(
      Scaffold(
        bottomNavigationBar: BarraPestanas(
          destinos: [for (final t in _destinos) _d(t)],
          actual: 2,
          onChanged: (_) {},
          central: (
            icono: Icons.qr_code,
            etiqueta: 'Escanear invitación',
            alTocar: () {},
          ),
        ),
      ),
      pantallaEntera: true,
    ),
  );
  await tester.pumpAndSettle();
}

void main() {
  for (final ancho in [320.0, 360.0, 412.0]) {
    testWidgets(
      'a $ancho px: el QR en el centro y cada destino de 48 px o más',
      (tester) async {
        await _montar(tester, ancho);
        final barra = tester.getRect(find.byType(BarraPestanas));
        final qr = tester.getRect(find.byKey(const ValueKey('accion-central')));
        expect((qr.center.dx - barra.center.dx).abs(), lessThan(0.5));
        for (final t in _destinos) {
          final destino = tester.getSize(find.byKey(ValueKey('destino-$t')));
          expect(destino.width, greaterThanOrEqualTo(Tactil.minimo), reason: t);
          expect(
            destino.height,
            greaterThanOrEqualTo(Tactil.minimo),
            reason: t,
          );
        }
      },
    );
  }

  testWidgets('a 320 px pasa la guía de área táctil de Android (48×48)', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await _montar(tester, 320);
    await expectLater(tester, meetsGuideline(androidTapTargetGuideline));
    await expectLater(tester, meetsGuideline(iOSTapTargetGuideline));
    semantica.dispose();
  });
}
