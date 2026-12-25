import 'package:aportaya_diseno/moviles/alcance_haptica.dart';
import 'package:aportaya_diseno/moviles/teclado_numerico.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _HapticaDeEspia implements HapticaDeInterfaz {
  int selecciones = 0;
  @override
  Future<void> seleccion() async => selecciones += 1;
  @override
  Future<void> botonPrimario() async {}
  @override
  Future<void> avisoDeCredencialesIncorrectas() async {}
  @override
  Future<void> exito() async {}
  @override
  Future<void> errorQueBloqueaDinero() async {}
}

/// H4.S3.M7: teclas circulares y háptico de selección.
void main() {
  testWidgets('cada tecla emite el háptico de selección y su valor', (
    tester,
  ) async {
    final haptica = _HapticaDeEspia();
    final pulsadas = <String>[];
    var borrados = 0;
    await tester.pumpWidget(
      conTema(
        AlcanceHaptica(
          haptica: haptica,
          child: TecladoNumerico(
            onTecla: pulsadas.add,
            onBorrar: () => borrados += 1,
          ),
        ),
      ),
    );
    await tester.tap(find.bySemanticsLabel('7'));
    await tester.tap(find.bySemanticsLabel('coma decimal'));
    await tester.tap(find.bySemanticsLabel('Borrar'));
    expect(pulsadas, ['7', ',']);
    expect(borrados, 1);
    expect(haptica.selecciones, 3);
  });

  testWidgets('sin AlcanceHaptica funciona igual', (tester) async {
    final pulsadas = <String>[];
    await tester.pumpWidget(
      conTema(TecladoNumerico(onTecla: pulsadas.add, onBorrar: () {})),
    );
    await tester.tap(find.bySemanticsLabel('0'));
    expect(pulsadas, ['0']);
  });

  testWidgets('las teclas son círculos y miden al menos 48 dp', (tester) async {
    await tester.pumpWidget(
      conTema(TecladoNumerico(onTecla: (_) {}, onBorrar: () {})),
    );
    final circulos = tester
        .widgetList<Container>(find.byType(Container))
        .where(
          (c) =>
              c.decoration is BoxDecoration &&
              (c.decoration! as BoxDecoration).shape == BoxShape.circle,
        );
    expect(circulos.length, 12); // 0-9, coma y borrar
    for (final tecla in find.byType(InkWell).evaluate()) {
      final caja = tecla.renderObject! as RenderBox;
      expect(caja.size.height, greaterThanOrEqualTo(48));
    }
  });

  testWidgets('sin coma la celda queda vacía y no se puede tocar', (
    tester,
  ) async {
    await tester.pumpWidget(
      conTema(
        TecladoNumerico(onTecla: (_) {}, onBorrar: () {}, conComa: false),
      ),
    );
    expect(find.bySemanticsLabel('coma decimal'), findsNothing);
  });

  testWidgets('al 200 % no desborda', (tester) async {
    await tester.pumpWidget(
      conTema(TecladoNumerico(onTecla: (_) {}, onBorrar: () {}), escala: 2),
    );
    expect(tester.takeException(), isNull);
  });
}
