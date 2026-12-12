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

  // Recorrido web dec5: en 360 dp el estado al lado partía «Participás» por la mitad de la palabra.
  void ancho(WidgetTester tester, double w) {
    tester.view.physicalSize = Size(w, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
  }

  testWidgets(
    'correcto: con ancho de sobra (412 dp) el estado va al lado del nombre',
    (tester) async {
      ancho(tester, 412);
      await tester.pumpWidget(conTema(tarjeta(turnos: 10)));
      final nombre = tester.getTopLeft(find.text('La Ramada'));
      final chip = tester.getTopLeft(find.text('Al día'));
      expect(chip.dx, greaterThan(nombre.dx));
      expect(
        chip.dy,
        lessThan(tester.getBottomLeft(find.text('Organiza Rosa A.')).dy),
      );
    },
  );

  testWidgets('límite: con poco ancho (360 dp) el estado baja debajo del rol', (
    tester,
  ) async {
    ancho(tester, 360);
    await tester.pumpWidget(conTema(tarjeta(turnos: 10)));
    final rol = tester.getBottomLeft(find.text('Organiza Rosa A.'));
    final chip = tester.getTopLeft(find.text('Al día'));
    expect(chip.dy, greaterThanOrEqualTo(rol.dy));
    expect(tester.takeException(), isNull);
  });

  testWidgets('inválido: un estado largo a 360 dp no parte el texto del rol', (
    tester,
  ) async {
    ancho(tester, 360);
    await tester.pumpWidget(
      conTema(
        ItemPasanaku(
          nombre: 'Grupo',
          rol: 'Participás en este grupo',
          avance: 0,
          estado: 'Estado no disponible',
          turnos: 10,
          onTap: () {},
        ),
      ),
    );
    // La columna del texto conserva casi todo el ancho (la tarjeta mide ~296 dp de ancho útil, la
    // rueda ~48): al lado, el chip le dejaba la mitad (≈ 118 dp) y el rol se partía por la mitad
    // de la palabra. La fuente de pruebas mide más ancho que la real, por eso se mide la columna
    // y no el alto del texto.
    final columna = find
        .ancestor(
          of: find.text('Participás en este grupo'),
          matching: find.byType(Column),
        )
        .first;
    expect(tester.getSize(columna).width, greaterThan(200));
    expect(tester.takeException(), isNull);
  });
}
