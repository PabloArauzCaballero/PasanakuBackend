import 'package:aportaya_movil/pantallas/notificaciones/pantalla_de_bandeja.dart';
import 'package:aportaya_movil/pantallas/notificaciones/textos.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../notificaciones/bandeja_de_prueba.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// CU-184 · la bandeja con texto al 130 %, en tres anchos y dos temas. El servidor es el doble.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final (ancho, alto) in [
    (360.0, 740.0),
    (412.0, 850.0),
    (600.0, 960.0),
  ]) {
    for (final brillo in Brightness.values) {
      for (final estado in ['datos', 'publicidad', 'vacia', 'error']) {
        final nombre = '$estado-${brillo.name}-${ancho.toInt()}';
        testWidgets('bandeja · $nombre', (tester) async {
          tester.view.physicalSize = Size(ancho, alto);
          tester.view.devicePixelRatio = 1;
          tester.platformDispatcher.textScaleFactorTestValue = 1.3;
          addTearDown(tester.view.reset);
          addTearDown(tester.platformDispatcher.clearAllTestValues);
          // Fechas viejas y fijas: lo que se dibuja no depende del día en que corre.
          final dia = DateTime(2026, 11, 3, 9);
          final servidor = ServidorDeAvisos();
          if (estado == 'error') servidor.fallas['/bandeja'] = 503;
          if (estado != 'vacia') {
            servidor
              ..llega(1, dia, titulo: 'Se acreditó tu recarga')
              ..llega(
                2,
                dia.subtract(const Duration(hours: 2)),
                titulo: 'Tu retiro no salió y el saldo volvió a tu billetera',
                leido: true,
              )
              ..llega(
                3,
                dia.subtract(const Duration(days: 1)),
                titulo: 'Tu cuenta quedó protegida',
              )
              ..llega(4, dia, titulo: 'Hay ofertas', grupo: 'PUBLICIDAD');
          }
          final sesion = await sesionActivaDePrueba();
          await tester.pumpWidget(
            conApp(
              const PantallaDeBandeja(),
              dio: dioSimulado().dio..httpClientAdapter = servidor,
              brillo: brillo,
              movimientoReducido: true,
              extra: [sesionProvider.overrideWith((ref) => sesion)],
            ),
          );
          await asentar(tester);
          if (estado == 'publicidad') {
            await tester.tap(
              find.textContaining(TextosNotificaciones.publicidad),
            );
            await asentar(tester);
          }
          expect(tester.takeException(), isNull);
          await expectLater(
            find.byType(PantallaDeBandeja),
            matchesGoldenFile('goldens/e8-bandeja-$nombre.png'),
          );
        });
      }
    }
  }
}
