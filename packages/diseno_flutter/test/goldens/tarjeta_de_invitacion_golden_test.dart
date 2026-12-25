import 'package:aportaya_diseno/organismos/tarjeta_de_invitacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H7.S2.M2 · la tarjeta de invitación en claro y oscuro y en tres anchos. Línea base hecha en
/// Linux (el job «App — goldens (Linux)» es el árbitro). Datos sintéticos y declarados.
void main() {
  for (final ancho in [360, 412, 600]) {
    for (final (nombre, brillo) in [
      ('claro', Brightness.light),
      ('oscuro', Brightness.dark),
    ]) {
      testWidgets('tarjeta de invitación · $nombre · $ancho dp', (t) async {
        t.view.physicalSize = Size(ancho.toDouble(), 640);
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        await t.pumpWidget(
          conTema(
            const Padding(
              padding: EdgeInsets.all(16),
              child: Center(
                child: TarjetaDeInvitacion(
                  nombre: 'Pasanaku de prueba',
                  resumen: 'Bs 250,00 por período',
                  enlace: 'https://app.aportaya.example/unirse/ABC123',
                ),
              ),
            ),
            brillo: brillo,
            pantallaEntera: false,
          ),
        );
        await t.pumpAndSettle();
        await expectLater(
          find.byType(Scaffold),
          matchesGoldenFile(
            'goldens/tarjeta_de_invitacion/tarjeta_${nombre}_$ancho.png',
          ),
        );
      });
    }
  }
}
