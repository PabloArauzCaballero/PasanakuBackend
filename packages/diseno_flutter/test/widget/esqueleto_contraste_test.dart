import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

double _razon(Color a, Color b) {
  final la = a.computeLuminance();
  final lb = b.computeLuminance();
  final alta = la > lb ? la : lb;
  final baja = la > lb ? lb : la;
  return (alta + 0.05) / (baja + 0.05);
}

/// Hallazgo de dec3: la barra de carga en claro (`surface2`) valía 1,02:1 contra el fondo.
void main() {
  Color? colorDeLaBarra(WidgetTester t) {
    final caja = t.widget<Container>(
      find
          .descendant(
            of: find.byType(Esqueleto),
            matching: find.byType(Container),
          )
          .first,
    );
    return (caja.decoration as BoxDecoration).color;
  }

  testWidgets('claro: la barra se distingue del fondo y de la tarjeta', (
    t,
  ) async {
    await t.pumpWidget(conTema(const Esqueleto(filas: 1)));
    final barra = colorDeLaBarra(t)!;
    expect(_razon(barra, Tokens.claro.bg), greaterThanOrEqualTo(1.3));
    expect(_razon(barra, Tokens.claro.surface), greaterThanOrEqualTo(1.3));
  });

  testWidgets('oscuro: la barra conserva su separación del fondo', (t) async {
    await t.pumpWidget(
      conTema(const Esqueleto(filas: 1), brillo: Brightness.dark),
    );
    final barra = colorDeLaBarra(t)!;
    expect(_razon(barra, Tokens.oscuro.bg), greaterThanOrEqualTo(1.2));
  });
}
