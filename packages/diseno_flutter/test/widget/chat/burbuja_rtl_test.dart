import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

/// R0 #11: las burbujas se espejan en idiomas de derecha a izquierda.
void main() {
  Widget en(TextDirection d, {required bool mia}) => conTema(
    Directionality(
      textDirection: d,
      child: BurbujaDeMensaje(esMia: mia, hora: '10:42', texto: 'hola'),
    ),
  );

  Future<({double inicio, double fin, double ancho})> posicion(
    WidgetTester t,
    TextDirection d, {
    required bool mia,
  }) async {
    t.view.physicalSize = const Size(360, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(en(d, mia: mia));
    final caja = find.byType(DecoratedBox).first;
    return (
      inicio: t.getTopLeft(caja).dx,
      fin: t.getTopRight(caja).dx,
      ancho: 360.0,
    );
  }

  testWidgets(
    'correcto (LTR): la mía a la derecha, la del socio a la izquierda',
    (t) async {
      final mia = await posicion(t, TextDirection.ltr, mia: true);
      expect(mia.fin, closeTo(mia.ancho - Espacio.s4, 1));
      final suya = await posicion(t, TextDirection.ltr, mia: false);
      expect(suya.inicio, closeTo(Espacio.s4, 1));
    },
  );

  testWidgets(
    'RTL: se espeja, la mía a la izquierda y la del socio a la derecha',
    (t) async {
      final mia = await posicion(t, TextDirection.rtl, mia: true);
      expect(mia.inicio, closeTo(Espacio.s4, 1));
      final suya = await posicion(t, TextDirection.rtl, mia: false);
      expect(suya.fin, closeTo(suya.ancho - Espacio.s4, 1));
    },
  );

  testWidgets('RTL: la esquina chica (la «cola») va del lado del emisor', (
    t,
  ) async {
    await t.pumpWidget(en(TextDirection.rtl, mia: true));
    final deco = t.widget<DecoratedBox>(find.byType(DecoratedBox).first);
    final r = (deco.decoration as BoxDecoration).borderRadius!.resolve(
      TextDirection.rtl,
    );
    // Mía en RTL: lado del emisor = izquierda → esquina inferior izquierda chica.
    expect(r.bottomLeft.x, lessThan(r.bottomRight.x));
  });

  testWidgets('límite: sin Directionality explícita el espejo no rompe nada', (
    t,
  ) async {
    await t.pumpWidget(
      conTema(
        const BurbujaDeMensaje(esMia: false, hora: '9:00', texto: 'hola'),
      ),
    );
    expect(find.text('hola'), findsOneWidget);
  });
}
