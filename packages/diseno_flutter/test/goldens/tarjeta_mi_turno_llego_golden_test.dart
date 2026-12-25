import 'package:aportaya_diseno/organismos/tarjeta_mi_turno_llego.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H7.S2.M3 · «Mi turno llegó» en claro y oscuro y en tres anchos. Línea base hecha en Linux.
/// Datos sintéticos y declarados: ningún nombre ni importe es de una persona.
void main() {
  for (final ancho in [360, 412, 600]) {
    for (final (nombre, brillo) in [
      ('claro', Brightness.light),
      ('oscuro', Brightness.dark),
    ]) {
      testWidgets('mi turno llegó · $nombre · $ancho dp', (t) async {
        t.view.physicalSize = Size(ancho.toDouble(), 420);
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        await t.pumpWidget(
          conTema(
            const Padding(
              padding: EdgeInsets.all(16),
              child: Align(
                alignment: Alignment.topCenter,
                child: TarjetaMiTurnoLlego(
                  monto: '2400.00',
                  moneda: 'BOB',
                  grupo: 'Pasanaku de prueba',
                  turno: 3,
                ),
              ),
            ),
            brillo: brillo,
          ),
        );
        await t.pumpAndSettle();
        await expectLater(
          find.byType(Scaffold),
          matchesGoldenFile(
            'goldens/tarjeta_mi_turno_llego/turno_${nombre}_$ancho.png',
          ),
        );
      });
    }
  }
}
