import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

// H8.S2.M2 · hallazgo del peor caso: «El orden reproducido coincide con el guardado.» se
// cortaba con «…» a 360 dp. Un estado que se corta pierde lo que dice (regla 95.2): el
// texto entra COMPLETO, en varias líneas si hace falta. Datos SINTÉTICOS.
const _frase = 'El orden reproducido coincide con el guardado.';

/// ¿El texto se pinta cortado con puntos suspensivos?
bool _cortado(WidgetTester t) {
  final r = t.renderObject<RenderParagraph>(find.text(_frase));
  return r.didExceedMaxLines;
}

void main() {
  for (final brillo in Brightness.values) {
    testWidgets(
      'correcto: una frase corta cabe en una línea · ${brillo.name}',
      (t) async {
        pantallaChica(t);
        await t.pumpWidget(
          conTema(
            const ChipEstado(texto: 'Al día', tono: Tono.ok),
            brillo: brillo,
          ),
        );
        expect(find.text('Al día'), findsOneWidget);
        expect(t.takeException(), isNull);
      },
    );

    testWidgets(
      'límite: la frase larga a 360 dp y 200 % no se corta · ${brillo.name}',
      (t) async {
        pantallaChica(t);
        await t.pumpWidget(
          conTema(
            const ChipEstado(texto: _frase, tono: Tono.ok),
            brillo: brillo,
            escala: 2,
          ),
        );
        expect(find.text(_frase), findsOneWidget);
        expect(_cortado(t), isFalse);
        expect(t.takeException(), isNull);
      },
    );

    testWidgets(
      'inválido: un texto de 300 letras sin espacios no desborda · ${brillo.name}',
      (t) async {
        pantallaChica(t);
        await t.pumpWidget(
          conTema(
            ChipEstado(texto: 'x' * 300, tono: Tono.error),
            brillo: brillo,
            escala: 2,
          ),
        );
        expect(t.takeException(), isNull);
      },
    );
  }

  testWidgets(
    'límite: con `unaLinea` (celda de alto fijo) corta en una línea y no desborda',
    (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          const SizedBox(
            width: 140,
            child: ChipEstado(texto: _frase, tono: Tono.ok, unaLinea: true),
          ),
          escala: 2,
        ),
      );
      expect(_cortado(t), isTrue);
      expect(t.takeException(), isNull);
    },
  );
}
