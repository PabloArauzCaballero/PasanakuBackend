import 'package:aportaya_diseno/atomos/icono_de_categoria.dart';
import 'package:aportaya_diseno/atomos/respaldo_de_foto.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

void main() {
  Future<void> montar(WidgetTester t, double lado) => t.pumpWidget(
    conTema(
      Center(
        child: SizedBox.square(
          dimension: lado,
          child: RespaldoDeFoto(icono: iconoDeCategoria('MASCOTAS')),
        ),
      ),
    ),
  );

  testWidgets('llena el lugar de la foto y muestra su ícono', (t) async {
    await montar(t, 160);
    expect(t.getSize(find.byType(RespaldoDeFoto)), const Size.square(160));
    expect(find.byIcon(iconoDeCategoria('MASCOTAS')), findsOneWidget);
  });

  testWidgets('el ícono acompaña al tamaño, con tope', (t) async {
    double icono() => t.widget<Icon>(find.byType(Icon)).size!;
    await montar(t, 48);
    final chico = icono();
    await montar(t, 160);
    final mediano = icono();
    await montar(t, 500);
    expect(chico, lessThan(mediano));
    expect(icono(), 48);
    expect(t.takeException(), isNull);
  });

  testWidgets('no le agrega nada al lector de pantalla', (t) async {
    final asa = t.ensureSemantics();
    await montar(t, 160);
    expect(
      find.descendant(
        of: find.byType(RespaldoDeFoto),
        matching: find.bySemanticsLabel(RegExp('.+')),
      ),
      findsNothing,
    );
    asa.dispose();
  });
}
