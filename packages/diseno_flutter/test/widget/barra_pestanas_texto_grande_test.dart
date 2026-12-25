import 'dart:io';

import 'package:aportaya_diseno/moviles/barra_pestanas.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-14 (EJEC-3z2, H12.S3.M7): con el texto agrandado, las etiquetas de la barra
/// crecen todas por igual hasta donde la más larga («Movimientos») entra en su columna.
/// Antes solo «Movimientos» se achicaba (`FittedBox`) y al 200 % quedaba de otro tamaño
/// que «Inicio», «Grupos» y «Perfil».
const _textos = ['Inicio', 'Grupos', 'Movimientos', 'Perfil'];

Widget _barra() => Scaffold(
  body: const SizedBox.expand(),
  bottomNavigationBar: BarraPestanas(
    destinos: [
      for (final t in _textos)
        (
          texto: t,
          icono: Icons.circle_outlined,
          iconoActivo: Icons.circle,
          novedades: 0,
        ),
    ],
    actual: 0,
    onChanged: (_) {},
    central: (icono: Icons.qr_code, etiqueta: 'Escanear', alTocar: () {}),
  ),
);

/// La escala con la que se dibuja cada etiqueta, contando el achique del `FittedBox`.
Map<String, double> _escalas(WidgetTester t) => {
  for (final texto in _textos)
    texto: () {
      final parrafo = t.renderObject<RenderParagraph>(
        find.descendant(
          of: find.byType(BarraPestanas),
          matching: find.text(texto),
        ),
      );
      final caja = t.renderObject<RenderBox>(
        find.ancestor(of: find.text(texto), matching: find.byType(FittedBox)),
      );
      final achique = caja.size.width / parrafo.size.width;
      return parrafo.textScaler.scale(1) * (achique < 1 ? achique : 1);
    }(),
};

Future<void> _montar(WidgetTester t, double escala, double ancho) async {
  t.view.devicePixelRatio = 1;
  t.view.physicalSize = Size(ancho, 800);
  addTearDown(t.view.reset);
  await t.pumpWidget(conTema(_barra(), escala: escala, pantallaEntera: true));
  await t.pumpAndSettle();
}

/// Con la fuente de prueba de Flutter (un cuadrado por letra) «Movimientos» mide el
/// doble que en la app: la medida solo vale con la fuente real de la barra.
Future<void> _cargarInstrument() async {
  final cargador = FontLoader('Instrument');
  for (final w in [400, 500, 600]) {
    cargador.addFont(
      File(
        'lib/fuentes/Instrument-$w.ttf',
      ).readAsBytes().then((b) => ByteData.view(b.buffer)),
    );
  }
  await cargador.load();
}

void main() {
  setUpAll(_cargarInstrument);
  for (final ancho in [360.0, 768.0]) {
    for (final escala in [1.0, 1.3, 2.0]) {
      testWidgets('a $ancho px y texto ${(escala * 100).round()} %: todas las '
          'etiquetas del mismo tamaño, enteras y sin desborde', (t) async {
        await _montar(t, escala, ancho);
        final escalas = _escalas(t);
        final minima = escalas.values.reduce((a, b) => a < b ? a : b);
        final maxima = escalas.values.reduce((a, b) => a > b ? a : b);
        expect(
          maxima - minima,
          lessThan(0.01),
          reason: 'escalas distintas en la misma barra: $escalas',
        );
        expect(minima, greaterThanOrEqualTo(1), reason: '$escalas');
        expect(minima, lessThanOrEqualTo(escala + 0.001), reason: '$escalas');
        for (final texto in _textos) {
          expect(
            t
                .renderObject<RenderParagraph>(
                  find.descendant(
                    of: find.byType(BarraPestanas),
                    matching: find.text(texto),
                  ),
                )
                .didExceedMaxLines,
            isFalse,
            reason: '$texto cortado',
          );
        }
        expect(t.takeException(), isNull);
      });
    }
  }

  testWidgets('a 768 px y 200 % hay lugar: las etiquetas crecen al 200 %', (
    t,
  ) async {
    await _montar(t, 2, 768);
    expect(
      _escalas(t).values.every((e) => (e - 2).abs() < 0.01),
      isTrue,
      reason: '${_escalas(t)}',
    );
  });
}
