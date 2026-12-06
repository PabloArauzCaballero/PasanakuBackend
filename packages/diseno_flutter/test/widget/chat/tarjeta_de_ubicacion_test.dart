import 'package:aportaya_diseno/organismos/chat/tarjeta_de_ubicacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

void main() {
  testWidgets(
    'dos salidas con nombre accesible y 48 dp; etiqueta y coordenadas',
    (t) async {
      final s = t.ensureSemantics();
      final abiertas = <String>[];
      await t.pumpWidget(
        conTema(
          TarjetaDeUbicacion(
            coordenadas: '-16.50000, -68.15000',
            etiqueta: 'Puerta del depósito',
            vistaPrevia: const ColoredBox(color: Color(0x00000000)),
            onAbrirGoogleMaps: () => abiertas.add('google'),
            onAbrirAppleMaps: () => abiertas.add('apple'),
          ),
        ),
      );
      expect(find.text('Puerta del depósito'), findsOneWidget);
      expect(find.text('-16.50000, -68.15000'), findsOneWidget);
      expect(
        find.bySemanticsLabel('Mapa de Puerta del depósito'),
        findsOneWidget,
      );
      for (final nombre in ['Abrir en Google Maps', 'Abrir en Apple Maps']) {
        final b = find.widgetWithText(TextButton, nombre);
        expect(t.getSize(b).height, greaterThanOrEqualTo(48));
        await t.tap(b);
      }
      expect(abiertas, ['google', 'apple']);
      s.dispose();
    },
  );

  testWidgets('sin etiqueta ni Apple Maps (Android): una salida', (t) async {
    await t.pumpWidget(
      conTema(
        TarjetaDeUbicacion(
          coordenadas: '0.00000, 0.00000',
          vistaPrevia: const SizedBox.expand(),
          onAbrirGoogleMaps: () {},
        ),
      ),
    );
    expect(find.byType(TextButton), findsOneWidget);
  });

  testWidgets('a 360 dp con letra x2 no desborda', (t) async {
    t.view.physicalSize = const Size(360, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(
      conTema(
        TarjetaDeUbicacion(
          coordenadas: '-16.50000, -68.15000',
          etiqueta: 'Una etiqueta bastante larga para ver cómo se acomoda',
          vistaPrevia: const SizedBox.expand(),
          onAbrirGoogleMaps: () {},
          onAbrirAppleMaps: () {},
        ),
        escala: 2,
      ),
    );
    expect(t.takeException(), isNull);
  });
}
