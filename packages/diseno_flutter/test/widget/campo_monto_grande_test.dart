import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _campo(
  ValueChanged<String?> onChanged, {
  List<int> sugeridos = const [],
  double escala = 1,
  String accion = 'Vas a enviar',
}) => conTema(
  Scaffold(
    body: CampoMontoGrande(
      etiqueta: 'Monto a recargar',
      onChanged: onChanged,
      sugeridos: sugeridos,
      accion: accion,
    ),
  ),
  escala: escala,
  pantallaEntera: true,
);

/// ADR-053: el importe es la cifra protagonista, con el mismo contrato que CampoMonto.
void main() {
  testWidgets('devuelve la cadena del contrato, nunca un double', (
    tester,
  ) async {
    String? ultimo = 'sin-cambio';
    await tester.pumpWidget(_campo((v) => ultimo = v));
    await tester.enterText(find.byType(TextField), '1.240,5');
    expect(ultimo, '1240.50');
    await tester.enterText(find.byType(TextField), 'abc');
    // El formateador solo deja pasar dígitos, puntos y comas: lo escrito queda vacío.
    expect(ultimo, isNull);
  });

  testWidgets('dice lo que la persona está por hacer: cargar no es enviar', (
    tester,
  ) async {
    await tester.pumpWidget(_campo((_) {}, accion: 'Vas a cargar'));
    await tester.enterText(find.byType(TextField), '50');
    await tester.pump();
    expect(find.text('Vas a cargar Bs 50,00'), findsOneWidget);
    expect(find.textContaining('Vas a enviar'), findsNothing);
  });

  testWidgets('«12.50» viaja como 12.50 y se muestra lo que se va a enviar', (
    tester,
  ) async {
    String? ultimo;
    await tester.pumpWidget(_campo((v) => ultimo = v));
    await tester.enterText(find.byType(TextField), '12.50');
    await tester.pump();
    expect(ultimo, '12.50');
    expect(find.text('Vas a enviar Bs 12,50'), findsOneWidget);
    await tester.enterText(find.byType(TextField), '1,250.50');
    await tester.pump();
    expect(ultimo, isNull);
    expect(find.text('Escribí un monto como 1.240,50'), findsOneWidget);
  });

  testWidgets('tiene nombre accesible y la etiqueta se ve', (tester) async {
    final semantica = tester.ensureSemantics();
    await tester.pumpWidget(_campo((_) {}));
    expect(find.text('Monto a recargar'), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('Monto a recargar')), findsWidgets);
    semantica.dispose();
  });

  testWidgets('los montos sugeridos rellenan el campo y se marcan', (
    tester,
  ) async {
    String? ultimo;
    await tester.pumpWidget(
      _campo((v) => ultimo = v, sugeridos: const [50, 100]),
    );
    await tester.tap(find.text('Bs 100'));
    await tester.pump();
    expect(ultimo, '100.00');
    expect(
      tester.widget<TextField>(find.byType(TextField)).controller!.text,
      '100',
    );
  });

  testWidgets('a 320 px y texto al 200 % no desborda', (tester) async {
    tester.view.physicalSize = const Size(320, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      _campo((_) {}, sugeridos: const [50, 100, 200, 500], escala: 2),
    );
    await tester.enterText(find.byType(TextField), '9.999.999,99');
    await tester.pumpAndSettle();
    expect(tester.takeException(), isNull);
  });

  // H6.S1.M2 (teclado propio): correcto, límite e inválido.
  Widget propio(ValueChanged<String?> onChanged) => conTema(
    Scaffold(
      body: SingleChildScrollView(
        child: CampoMontoGrande(
          etiqueta: 'Monto a recargar',
          onChanged: onChanged,
          tecladoPropio: true,
        ),
      ),
    ),
    pantallaEntera: true,
  );

  Future<void> teclas(WidgetTester t, List<String> ts) async {
    for (final k in ts) {
      await t.tap(find.bySemanticsLabel(k == ',' ? 'coma decimal' : k).last);
      await t.pump();
    }
  }

  testWidgets(
    'teclado propio · correcto: 1,2 5 → 12.50 y el campo no abre el del sistema',
    (tester) async {
      final semantica = tester.ensureSemantics();
      String? ultimo;
      await tester.pumpWidget(propio((v) => ultimo = v));
      expect(tester.widget<TextField>(find.byType(TextField)).readOnly, isTrue);
      await teclas(tester, ['1', '2', ',', '5']);
      expect(ultimo, '12.50');
      await teclas(tester, ['Borrar']);
      expect(ultimo, '12.00');
      semantica.dispose();
    },
  );

  testWidgets(
    'teclado propio · límite: coma inicial, un solo separador, sin ceros a la izquierda',
    (tester) async {
      final semantica = tester.ensureSemantics();
      String? ultimo;
      await tester.pumpWidget(propio((v) => ultimo = v));
      await teclas(tester, [',', '5']);
      expect(ultimo, '0.50');
      await teclas(tester, [',']);
      expect(find.text('0,5'), findsOneWidget);
      await teclas(tester, ['Borrar', 'Borrar', 'Borrar', 'Borrar']);
      expect(ultimo, isNull);
      await teclas(tester, ['0', '7']);
      expect(ultimo, '7.00');
      semantica.dispose();
    },
  );

  testWidgets(
    'teclado propio · inválido: tres decimales se señalan y no viajan',
    (tester) async {
      final semantica = tester.ensureSemantics();
      String? ultimo = 'sin-cambio';
      await tester.pumpWidget(propio((v) => ultimo = v));
      await teclas(tester, ['1', ',', '2', '5', '9']);
      expect(ultimo, isNull);
      expect(find.text('Escribí un monto como 1.240,50'), findsOneWidget);
      semantica.dispose();
    },
  );
}
