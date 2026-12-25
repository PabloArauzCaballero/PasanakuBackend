import 'dart:io';

import 'package:aportaya_diseno/atomos/icono_de_categoria.dart';
import 'package:flutter_test/flutter_test.dart';

/// El ícono de cada categoría sale de su código. Los códigos se leen de la semilla real: si
/// se siembra una categoría nueva sin ícono propio, esto lo dice.
void main() {
  test('correcto: cada categoría sembrada tiene un ícono propio', () {
    final semilla = File(
      '../../sql/60_semillas/27-categorias-comerciales.sql',
    ).readAsStringSync();
    final codigos = [
      for (final m in RegExp(
        r"^\s*\('([A-Z_]+)',",
        multiLine: true,
      ).allMatches(semilla))
        m.group(1)!,
    ];
    expect(codigos, isNotEmpty);
    expect(iconosPorCategoria.keys, containsAll(codigos));
    expect(codigos.map(iconoDeCategoria).toSet(), hasLength(codigos.length));
    // En el orden del carrusel, dos vecinas no comparten tono.
    for (var i = 1; i < codigos.length; i++) {
      expect(
        tinteDeCategoria(codigos[i]),
        isNot(tinteDeCategoria(codigos[i - 1])),
        reason: codigos[i],
      );
    }
  });

  test('límite: minúsculas y espacios no cambian la categoría', () {
    expect(iconoDeCategoria(' hogar '), iconosPorCategoria['HOGAR']);
  });

  test('inválido: un código desconocido o vacío cae en el neutro', () {
    for (final codigo in ['CATEGORIA_NUEVA', '']) {
      expect(iconoDeCategoria(codigo), iconoDeCategoriaDesconocida);
    }
    expect(
      iconosPorCategoria.values,
      isNot(contains(iconoDeCategoriaDesconocida)),
    );
  });
}
