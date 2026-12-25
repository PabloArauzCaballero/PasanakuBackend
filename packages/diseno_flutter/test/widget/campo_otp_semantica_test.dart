import 'dart:ui' show Tristate;

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';

/// El código se escribe en el camino de todo pago: con lector de pantalla cada celda tiene que
/// ser un campo de texto **habilitado** y con nombre. Antes el conjunto se anunciaba como un
/// campo deshabilitado y las celdas no tenían nombre.
void main() {
  Future<void> montar(
    WidgetTester t, {
    bool habilitado = true,
    String? error,
  }) => t.pumpWidget(
    MaterialApp(
      theme: temaDesde(Tokens.claro, Brightness.light),
      home: Scaffold(
        body: CampoOTP(
          onCompleto: (_) {},
          habilitado: habilitado,
          error: error,
        ),
      ),
    ),
  );
  SemanticsNode celda(int i) =>
      find.semantics.byLabel(RegExp('Dígito $i de 6')).evaluate().single;

  testWidgets('correcto: las seis celdas son campos habilitados con nombre', (
    t,
  ) async {
    await montar(t);
    for (var i = 1; i <= 6; i++) {
      final d = celda(i).getSemanticsData();
      expect(d.flagsCollection.isTextField, isTrue, reason: 'celda $i');
      expect(d.flagsCollection.isEnabled, Tristate.isTrue, reason: 'celda $i');
      expect(d.hasAction(SemanticsAction.tap), isTrue, reason: 'celda $i');
    }
    final grupo = find.semantics.byLabel('Código de verificación');
    expect(grupo, findsOne);
    expect(
      grupo.evaluate().single.getSemanticsData().flagsCollection.isTextField,
      isFalse,
    );
  });

  testWidgets('límite: con un dígito escrito, la celda dice su valor', (
    t,
  ) async {
    await montar(t);
    await t.enterText(find.byType(TextField).first, '4');
    await t.pump();
    expect(celda(1).getSemanticsData().value, '4');
  });

  testWidgets(
    'inválido: deshabilitado se anuncia así; el error se avisa solo',
    (t) async {
      await montar(t, habilitado: false, error: 'El código no coincide');
      expect(
        celda(1).getSemanticsData().flagsCollection.isEnabled,
        Tristate.isFalse,
      );
      expect(
        find.semantics
            .byLabel('El código no coincide')
            .evaluate()
            .single
            .getSemanticsData()
            .flagsCollection
            .isLiveRegion,
        isTrue,
      );
    },
  );
}
