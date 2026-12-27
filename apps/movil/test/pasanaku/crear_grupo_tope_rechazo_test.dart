import 'package:aportaya_movil/pantallas/pasanaku/tope_del_recargo.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cargar_fuentes_de_aplicacion.dart';
import 'ayudas_tope_del_recargo.dart';

/// H1.S2.M4 · el rechazo AP-CU20-11 explicado en su campo, y el campo con lector de pantalla y letra grande.
void main() {
  // La fuente de prueba es mucho más ancha que la real: los renglones se miden con la que se publica.
  setUpAll(cargarFuentesDeAplicacion);

  testWidgets(
    'rechazo AP-CU20-11: vuelve al campo con el máximo del servidor',
    (tester) async {
      await montarConAporte(
        tester,
        rechazo: {
          'codigo': 'AP-CU20-11',
          'mensaje': 'texto del backend que la app no muestra',
          'detalle': {'maximo': '80.00', 'moneda': 'BOB'},
          'trazaId': 'traza-tope',
        },
      );
      await tester.enterText(campoDelTope, '90');
      await tester.pump();
      await crearGrupo(tester);
      const motivo = 'El máximo es Bs 80,00. Bajá el monto o dejalo vacío.';
      expect(
        find.descendant(
          of: find.byType(CampoTopeDelRecargo),
          matching: find.text(motivo),
        ),
        findsOneWidget,
      );
      expect(find.textContaining('Revisá lo marcado'), findsOneWidget);
      expect(find.textContaining('traza-tope'), findsOneWidget);
      expect(find.textContaining('texto del backend'), findsNothing);
      await tester.enterText(campoDelTope, '80');
      await tester.pumpAndSettle();
      expect(find.text(motivo), findsNothing);
    },
  );

  testWidgets('rechazo AP-CU20-11 sin detalle: igual se explica en el campo', (
    tester,
  ) async {
    await montarConAporte(
      tester,
      rechazo: {
        'codigo': 'AP-CU20-11',
        'mensaje': 'x',
        'trazaId': 'traza-tope-2',
      },
    );
    await tester.enterText(campoDelTope, '90');
    await tester.pump();
    await crearGrupo(tester);
    expect(
      find.descendant(
        of: find.byType(CampoTopeDelRecargo),
        matching: find.textContaining('mayor que cero y de hasta 100'),
      ),
      findsOneWidget,
    );
  });

  testWidgets('accesible: el lector oye el nombre, la moneda y el error', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await montarConAporte(tester);
    final nodo = find.bySemanticsLabel(
      RegExp('Tope del recargo por atraso \\(opcional\\)'),
    );
    expect(nodo, findsOneWidget);
    expect(tester.getSemantics(nodo).flagsCollection.isTextField, isTrue);
    await tester.enterText(campoDelTope, '150');
    await tester.pump();
    expect(tester.getSemantics(nodo).toString(), contains(topePasado));
    semantica.dispose();
  });

  testWidgets('letra al 200 % en 360 px: nada se corta ni desborda', (
    tester,
  ) async {
    await montarConAporte(tester, tamano: const Size(360, 740), letra: 2);
    for (final (escrito, texto) in [('', ayudaDelTope), ('150', topePasado)]) {
      await tester.ensureVisible(campoDelTope);
      await tester.enterText(campoDelTope, escrito);
      await tester.pumpAndSettle();
      final parrafo = tester.renderObject<RenderParagraph>(
        find.descendant(of: find.text(texto), matching: find.byType(RichText)),
      );
      expect(parrafo.didExceedMaxLines, isFalse, reason: '«$texto» entero');
      expect(tester.takeException(), isNull);
    }
  });
}
