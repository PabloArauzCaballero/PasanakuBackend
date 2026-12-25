import 'dart:math';

import 'package:aportaya_diseno/atomos/contorno_de_control.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

double _contraste(Color a, Color b) {
  final (la, lb) = (a.computeLuminance(), b.computeLuminance());
  return (max(la, lb) + 0.05) / (min(la, lb) + 0.05);
}

/// WCAG 1.4.11: el contorno de un control vacío llega a 3:1 contra todo fondo donde vive.
void main() {
  for (final (nombre, t) in [
    ('claro', Tokens.claro),
    ('oscuro', Tokens.oscuro),
  ]) {
    test('el contorno de un control vacío se ve en $nombre', () {
      for (final fondo in [t.bg, t.surface, t.surface2, t.field]) {
        expect(_contraste(t.contornoDeControl, fondo), greaterThanOrEqualTo(3));
      }
    });

    test('el pie de una burbuja se lee en $nombre', () {
      for (final (texto, fondo) in [
        (t.text2, t.brandBg),
        (t.infoTexto, t.brandBg),
        (t.text2, t.surface),
        (t.errTexto, t.surface),
      ]) {
        expect(_contraste(texto, fondo), greaterThanOrEqualTo(4.5));
      }
    });
  }
}
