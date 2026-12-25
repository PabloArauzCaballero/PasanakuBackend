import 'package:aportaya_movil/pantallas/identidad/pantalla_portada.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_portada.dart';
import 'package:aportaya_movil/pantallas/identidad/vista_previa_de_billetera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H6.S3.M1 — la portada muestra la tarjeta héroe de la billetera como vista previa
/// cuando hay lugar, y se la ahorra en un teléfono chico. Datos sintéticos (saldo cero).
Future<void> _montar(
  WidgetTester tester, {
  required Size tamano,
  required double texto,
  Brightness brillo = Brightness.light,
}) async {
  tester.view.physicalSize = tamano;
  tester.view.devicePixelRatio = 1;
  tester.platformDispatcher.textScaleFactorTestValue = texto;
  addTearDown(tester.view.reset);
  addTearDown(tester.platformDispatcher.clearAllTestValues);
  final (:dio, adaptador: _) = dioSimulado();
  await tester.pumpWidget(
    conApp(
      const PantallaDePortada(),
      dio: dio,
      brillo: brillo,
      movimientoReducido: true,
    ),
  );
  await asentar(tester);
}

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  testWidgets('correcto: 412×915 muestra la vista previa con saldo en cero', (
    tester,
  ) async {
    await _montar(tester, tamano: const Size(412, 915), texto: 1);
    expect(find.byType(VistaPreviaDeBilletera), findsOneWidget);
    expect(find.text(TextosDePortada.vistaPrevia), findsOneWidget);
    expect(
      find.bySemanticsLabel(TextosDePortada.vistaPreviaLectura),
      findsOneWidget,
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('límite: 360×740 con texto 130 % no la muestra y no desborda', (
    tester,
  ) async {
    await _montar(tester, tamano: const Size(360, 740), texto: 1.3);
    expect(find.byType(VistaPreviaDeBilletera), findsNothing);
    expect(find.text('Crear mi cuenta'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  testWidgets('límite: la vista previa no se puede tocar ni ocultar', (
    tester,
  ) async {
    await _montar(tester, tamano: const Size(412, 915), texto: 1);
    expect(
      find.descendant(
        of: find.byType(VistaPreviaDeBilletera),
        matching: find.byType(IconButton),
      ),
      findsNothing,
    );
  });

  for (final brillo in [Brightness.light, Brightness.dark]) {
    final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
    testWidgets('golden portada con vista previa · $tema · 412×915', (
      tester,
    ) async {
      await _montar(
        tester,
        tamano: const Size(412, 915),
        texto: 1,
        brillo: brillo,
      );
      await expectLater(
        find.byType(PantallaDePortada),
        matchesGoldenFile('goldens/h6-s3-m1-portada-$tema-412.png'),
      );
    });
  }
}
