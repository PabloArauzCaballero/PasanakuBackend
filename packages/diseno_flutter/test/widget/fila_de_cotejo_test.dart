import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/fila_de_cotejo.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

void main() {
  for (final brillo in Brightness.values) {
    final tokens = brillo == Brightness.dark ? Tokens.oscuro : Tokens.claro;

    testWidgets('valores vacíos quedan pendientes, no aprobados: $brillo', (
      tester,
    ) async {
      await tester.pumpWidget(
        conTema(
          const FilaDeCotejo(campo: 'Nombres', declarado: '', leido: ''),
          brillo: brillo,
        ),
      );

      expect(find.byIcon(IconosDeMarca.listo), findsNothing);
      expect(find.byIcon(IconosDeMarca.circulo), findsOneWidget);
      expect(find.text('Pendiente de completar'), findsOneWidget);
      expect(
        tester.widget<Icon>(find.byIcon(IconosDeMarca.circulo)).color,
        tokens.text2,
      );
    });

    testWidgets('valores no vacíos iguales sí coinciden: $brillo', (
      tester,
    ) async {
      await tester.pumpWidget(
        conTema(
          const FilaDeCotejo(campo: 'Nombres', declarado: 'Ana', leido: 'Ana'),
          brillo: brillo,
        ),
      );

      expect(find.byIcon(IconosDeMarca.listo), findsOneWidget);
      expect(find.text('Ana'), findsOneWidget);
      expect(find.text('Pendiente de completar'), findsNothing);
      expect(
        tester.widget<Icon>(find.byIcon(IconosDeMarca.listo)).color,
        tokens.okTexto,
      );
    });

    testWidgets('valores distintos muestran discrepancia: $brillo', (
      tester,
    ) async {
      await tester.pumpWidget(
        conTema(
          const FilaDeCotejo(campo: 'Nombres', declarado: 'Ana', leido: 'Anea'),
          brillo: brillo,
        ),
      );

      expect(find.byIcon(IconosDeMarca.diferencia), findsOneWidget);
      expect(find.text('Declaraste: Ana'), findsOneWidget);
      expect(find.text('El documento dice: Anea'), findsOneWidget);
      expect(
        tester.widget<Icon>(find.byIcon(IconosDeMarca.diferencia)).color,
        tokens.avisoTexto,
      );
    });
  }
}
