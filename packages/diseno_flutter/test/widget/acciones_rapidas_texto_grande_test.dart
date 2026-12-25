import 'dart:io';

import 'package:aportaya_diseno/moleculas/acciones_rapidas.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-14 (EJEC-3z2, H12.S3.M7): a 360 px con el texto al 200 % los rótulos de las
/// acciones del saldo quedaban pegados («Aportar Recargar Retirar», captura M7 de H17).
/// Con texto > 1,3× se apilan: cada acción tiene su renglón y su rótulo entero.
const _textos = ['Aportar', 'Recargar', 'Retirar'];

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

Future<List<int>> _montar(WidgetTester t, double escala) async {
  final tocadas = <int>[];
  t.view.devicePixelRatio = 1;
  t.view.physicalSize = const Size(360, 800);
  addTearDown(t.view.reset);
  await t.pumpWidget(
    conTema(
      AccionesRapidas(
        destacada: 0,
        acciones: [
          for (final (i, texto) in _textos.indexed)
            (texto: texto, icono: Icons.add, onTap: () => tocadas.add(i)),
        ],
      ),
      escala: escala,
    ),
  );
  await t.pumpAndSettle();
  return tocadas;
}

/// Separación entre dos rótulos: 0 si se superponen.
double _separacion(Rect a, Rect b) {
  final dx = a.left > b.right
      ? a.left - b.right
      : (b.left > a.right ? b.left - a.right : 0.0);
  final dy = a.top > b.bottom
      ? a.top - b.bottom
      : (b.top > a.bottom ? b.top - a.bottom : 0.0);
  return dx > dy ? dx : dy;
}

void main() {
  setUpAll(_cargarInstrument);

  for (final escala in [1.0, 1.3, 2.0]) {
    testWidgets('a 360 px y texto ${(escala * 100).round()} %: rótulos '
        'enteros, separados y tocables', (t) async {
      final tocadas = await _montar(t, escala);
      final rects = [for (final x in _textos) t.getRect(find.text(x))];
      for (var i = 0; i < rects.length; i++) {
        for (var j = i + 1; j < rects.length; j++) {
          expect(
            _separacion(rects[i], rects[j]),
            greaterThanOrEqualTo(8),
            reason: '${_textos[i]} y ${_textos[j]} pegados: $rects',
          );
        }
      }
      for (final x in _textos) {
        expect(
          t.renderObject<RenderParagraph>(find.text(x)).didExceedMaxLines,
          isFalse,
          reason: '$x cortado',
        );
        await t.tap(find.text(x));
      }
      expect(tocadas, [0, 1, 2]);
      final apiladas = rects[0].top != rects[1].top;
      expect(apiladas, escala > AccionesRapidas.escalaDeApilado);
      expect(t.takeException(), isNull);
    });
  }
}
