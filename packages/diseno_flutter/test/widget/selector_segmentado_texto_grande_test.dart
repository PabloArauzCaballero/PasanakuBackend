import 'package:aportaya_diseno/atomos/selector_segmentado.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-14: al 200 % las opciones se apilan y se leen enteras («Transferencia», no
/// «Transf…»); al 100 % siguen lado a lado.
Widget _selector() => SelectorSegmentado<String>(
  opciones: const {'QR': 'Código QR', 'TR': 'Transferencia'},
  valor: 'QR',
  onChanged: (_) {},
);

void main() {
  testWidgets('al 100 % van lado a lado', (t) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(360, 800);
    addTearDown(t.view.reset);
    await t.pumpWidget(conTema(_selector()));
    final qr = t.getTopLeft(find.text('Código QR'));
    final tr = t.getTopLeft(find.text('Transferencia'));
    expect(qr.dy, tr.dy);
  });

  testWidgets('al 200 % se apilan y no desbordan a 360', (t) async {
    t.view.devicePixelRatio = 1;
    t.view.physicalSize = const Size(360, 800);
    addTearDown(t.view.reset);
    await t.pumpWidget(conTema(_selector(), escala: 2));
    final qr = t.getTopLeft(find.text('Código QR'));
    final tr = t.getTopLeft(find.text('Transferencia'));
    expect(tr.dy, greaterThan(qr.dy));
    expect(t.takeException(), isNull);
  });
}
