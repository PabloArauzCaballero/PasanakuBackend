import 'dart:typed_data';

import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// UX-M-25: el avatar de «Tú» salía como un círculo vacío cuando la foto no se podía
/// dibujar. Las iniciales quedan siempre debajo de la foto.
void main() {
  testWidgets('sin foto muestra las iniciales', (t) async {
    await t.pumpWidget(conTema(const Avatar(nombre: 'Ana Pérez')));
    expect(find.text('AP'), findsOneWidget);
  });

  testWidgets('con una foto que no decodifica siguen las iniciales', (t) async {
    await t.pumpWidget(
      conTema(Avatar(nombre: 'Ana Pérez', imagen: MemoryImage(Uint8List(4)))),
    );
    await t.pump();
    expect(find.text('AP'), findsOneWidget);
    expect(t.takeException(), isNull);
  });
}
