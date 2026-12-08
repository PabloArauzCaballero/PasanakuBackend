import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/rueda.dart';
import 'package:aportaya_diseno/moleculas/item_pasanaku.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S2.M5: la tarjeta de grupo con rueda, progreso y avatares apilados.
void main() {
  Widget tarjeta({
    int? turnos,
    List<String> miembros = const [],
    String nombre = 'La Ramada',
  }) => ItemPasanaku(
    nombre: nombre,
    rol: 'Organiza Rosa A.',
    avance: 0.5,
    estado: 'Al día',
    turnos: turnos,
    cobrados: 5,
    miTurno: 7,
    miembros: miembros,
    onTap: () {},
  );

  testWidgets('con turnos dibuja la rueda; sin turnos, el avatar de siempre', (
    tester,
  ) async {
    await tester.pumpWidget(conTema(tarjeta(turnos: 10)));
    expect(find.byType(Rueda), findsOneWidget);
    await tester.pumpWidget(conTema(tarjeta()));
    expect(find.byType(Rueda), findsNothing);
    expect(find.byType(Avatar), findsOneWidget);
  });

  testWidgets('apila los miembros y los dice con palabras', (tester) async {
    await tester.pumpWidget(
      conTema(tarjeta(turnos: 10, miembros: ['Rosa A', 'Luis B', 'Ana C'])),
    );
    expect(find.byType(AvataresApilados), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('3 personas')), findsOneWidget);
  });

  testWidgets('peor caso: nombre larguísimo al 200 % no desborda', (
    tester,
  ) async {
    await tester.pumpWidget(
      conTema(
        tarjeta(
          turnos: 12,
          miembros: List.generate(9, (i) => 'Persona $i'),
          nombre: 'Pasanaku de la familia Fernández Rodríguez de la Vega ' * 2,
        ),
        escala: 2,
      ),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets('sigue siendo un solo objetivo táctil con su etiqueta', (
    tester,
  ) async {
    await tester.pumpWidget(conTema(tarjeta(turnos: 10)));
    expect(
      find.bySemanticsLabel(RegExp('Grupo La Ramada, Al día')),
      findsOneWidget,
    );
    var toques = 0;
    await tester.pumpWidget(
      conTema(
        ItemPasanaku(
          nombre: 'G',
          rol: 'r',
          avance: 0,
          estado: 'e',
          onTap: () => toques += 1,
        ),
      ),
    );
    await tester.tap(find.byType(ItemPasanaku));
    expect(toques, 1);
  });
}
