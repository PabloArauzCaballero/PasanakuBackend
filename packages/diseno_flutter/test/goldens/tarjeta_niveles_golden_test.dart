import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S2.M1: los cuatro niveles de `Tarjeta`, en claro y oscuro. Línea base hecha en Linux.
BoxDecoration _decoracion(WidgetTester t, String texto) =>
    t
            .widget<Container>(
              find
                  .ancestor(
                    of: find.text(texto),
                    matching: find.byType(Container),
                  )
                  .first,
            )
            .decoration!
        as BoxDecoration;

void main() {
  testWidgets('cada nivel pinta lo suyo', (t) async {
    await t.pumpWidget(
      conTema(
        Column(
          children: [
            for (final n in NivelDeTarjeta.values)
              Tarjeta(nivel: n, child: Text(n.name)),
          ],
        ),
      ),
    );
    expect(_decoracion(t, 'plana').boxShadow, isNull);
    expect(_decoracion(t, 'plana').border, isNotNull);
    expect(_decoracion(t, 'elevada').boxShadow, hasLength(2));
    expect(_decoracion(t, 'heroe').gradient, isNotNull);
    expect(_decoracion(t, 'heroe').border, isNull);
    expect(_decoracion(t, 'vidrio').color, isNotNull);
    expect(find.byType(BackdropFilter), findsOneWidget);
  });

  testWidgets('el nivel por defecto sigue siendo el de siempre', (t) async {
    await t.pumpWidget(conTema(const Tarjeta(child: Text('x'))));
    expect(_decoracion(t, 'x').boxShadow, hasLength(2));
  });

  for (final (nombre, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('tarjeta niveles · $nombre', (t) async {
      pantallaChica(t);
      await t.pumpWidget(
        conTema(
          Column(
            key: const ValueKey('niveles'),
            spacing: Espacio.s3,
            children: [
              for (final n in NivelDeTarjeta.values)
                Tarjeta(nivel: n, child: Text(n.name)),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pumpAndSettle();
      await expectLater(
        find.byKey(const ValueKey('niveles')),
        matchesGoldenFile('goldens/tarjeta/niveles_$nombre.png'),
      );
    });
  }
}
