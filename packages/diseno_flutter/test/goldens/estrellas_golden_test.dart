import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Las estrellas en lectura (llenas, media, sin reseñas, compacta) y en entrada (con y sin
/// error), en claro y oscuro. Línea base hecha en Linux.
void main() {
  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('estrellas · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          Column(
            key: const ValueKey('estrellas'),
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              const Estrellas(promedio: '4.3', cantidad: 12),
              const SizedBox(height: Espacio.s2),
              const Estrellas(promedio: '5.0', cantidad: 1, compacta: true),
              const SizedBox(height: Espacio.s2),
              const Estrellas(promedio: null, cantidad: 0),
              const SizedBox(height: Espacio.s4),
              ElegirEstrellas(
                etiqueta: 'El producto',
                valor: 3,
                onChanged: (_) {},
              ),
              ElegirEstrellas(
                etiqueta: 'El socio',
                valor: 0,
                onChanged: (_) {},
                error: 'Elegí de 1 a 5 estrellas.',
              ),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byKey(const ValueKey('estrellas')),
        matchesGoldenFile('goldens/estrellas/estrellas_$nombre.png'),
      );
    });
  }
}
