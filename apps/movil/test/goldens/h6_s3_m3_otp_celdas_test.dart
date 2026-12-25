import 'package:aportaya_movil/pantallas/identidad/pantalla_mfa.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H6.S3.M3 — las celdas del código MFA: la que ya tiene dígito se distingue de la vacía.
/// Datos sintéticos.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ancho in [360.0, 412.0, 600.0]) {
    for (final brillo in [Brightness.light, Brightness.dark]) {
      final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
      testWidgets('MFA con tres dígitos · $tema · ${ancho.toInt()} dp', (
        tester,
      ) async {
        tester.view.physicalSize = Size(ancho, 800);
        tester.view.devicePixelRatio = 1;
        tester.platformDispatcher.textScaleFactorTestValue = 1.3;
        addTearDown(tester.view.reset);
        addTearDown(tester.platformDispatcher.clearAllTestValues);

        final (:dio, adaptador: _) = dioSimulado();
        await tester.pumpWidget(
          conApp(
            const PantallaDeMfa(),
            dio: dio,
            brillo: brillo,
            movimientoReducido: true,
          ),
        );
        await asentar(tester);

        final celdas = find.byType(TextField);
        expect(celdas, findsNWidgets(6));
        for (var i = 0; i < 3; i++) {
          await tester.enterText(celdas.at(i), '${i + 1}');
          await tester.pump();
        }
        // Correcto: lo escrito queda en su celda y el resto sigue vacío (límite: 3 de 6).
        for (var i = 0; i < 6; i++) {
          expect(
            tester.widget<TextField>(celdas.at(i)).controller!.text,
            i < 3 ? '${i + 1}' : isEmpty,
          );
        }
        // Deja terminar las transiciones de foco (el cursor parpadea: no hay settle).
        await tester.pump(const Duration(milliseconds: 500));
        expect(tester.takeException(), isNull);
        await expectLater(
          find.byType(PantallaDeMfa),
          matchesGoldenFile(
            'goldens/h6-s3-m3-mfa-celdas-$tema-${ancho.toInt()}.png',
          ),
        );
      });
    }
  }
}
