import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_crear_grupo.dart';
import 'ayudas_tope_del_recargo.dart';

/// H1.S2.M4 · R-GRP-24: el tope del recargo por atraso es opcional, va en la moneda del grupo y no pasa de 100.
void main() {
  Boton continuar(WidgetTester tester) =>
      tester.widget<Boton>(find.widgetWithText(Boton, 'Continuar'));

  testWidgets('vacío: dice cuál es el máximo, deja crear y no manda tope', (
    tester,
  ) async {
    final cuerpos = await montarConAporte(tester);
    expect(find.text('Tope del recargo por atraso (opcional)'), findsOneWidget);
    expect(find.text(ayudaDelTope), findsOneWidget);
    await siguientePaso(tester, veces: 2);
    expect(
      find.textContaining('Recargo por atraso: como máximo Bs 100,00'),
      findsOneWidget,
    );
    await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
    await asentar(tester);
    expect(cuerpos, hasLength(1));
    expect(cuerpos.single['topeRecargoMora'], isNull);
  });

  testWidgets('correcto: viaja en la moneda del grupo, como texto', (
    tester,
  ) async {
    final cuerpos = await montarConAporte(tester);
    await tester.enterText(campoDelTope, '35,5');
    await tester.pump();
    await siguientePaso(tester, veces: 2);
    expect(
      find.textContaining(
        'Recargo por atraso: como máximo Bs 35,50, y nunca más que la cuota.',
      ),
      findsOneWidget,
    );
    await tester.tap(find.widgetWithText(Boton, 'Crear grupo'));
    await asentar(tester);
    expect(cuerpos.single['topeRecargoMora'], {
      'monto': '35.50',
      'moneda': 'BOB',
    });
    expect((cuerpos.single['montoAporte'] as Map)['moneda'], 'BOB');
  });

  testWidgets('límite: 100 pasa y 100,01 no deja seguir', (tester) async {
    final cuerpos = await montarConAporte(tester);
    await tester.enterText(campoDelTope, '100,01');
    await tester.pump();
    expect(find.text(topePasado), findsOneWidget);
    expect(continuar(tester).onPressed, isNull);
    expect(
      continuar(tester).motivoDeBloqueo,
      'Corregí el tope del recargo o dejalo vacío para seguir.',
    );
    await tester.enterText(campoDelTope, '100');
    await tester.pump();
    expect(find.text(topePasado), findsNothing);
    await crearGrupo(tester);
    expect((cuerpos.single['topeRecargoMora'] as Map)['monto'], '100.00');
  });

  // Un texto que no es un monto no equivale a «sin tope»: crearía el grupo con 100 sin que la persona lo sepa.
  for (final (escrito, motivo) in [
    ('0,00', 'Escribí un monto mayor que cero o dejalo vacío.'),
    ('1.2.3', 'Escribí un monto como 35,50 o dejalo vacío.'),
    ('9' * 40, topePasado),
  ]) {
    testWidgets('inválido: «$escrito» se explica y no deja seguir', (
      tester,
    ) async {
      await montarConAporte(tester);
      await tester.enterText(campoDelTope, escrito);
      await tester.pump();
      expect(find.text(motivo), findsOneWidget);
      expect(continuar(tester).onPressed, isNull);
      await tester.enterText(campoDelTope, '');
      await tester.pump();
      expect(find.text(motivo), findsNothing);
      expect(continuar(tester).onPressed, isNotNull);
    });
  }

  testWidgets('lo escrito sigue ahí al ir al paso siguiente y volver', (
    tester,
  ) async {
    await montarConAporte(tester);
    await tester.enterText(campoDelTope, '35,50');
    await tester.pump();
    await siguientePaso(tester);
    await pasoAnterior(tester);
    expect(tester.widget<EditableText>(campoDelTope).controller.text, '35,50');
  });
}
