import 'package:aportaya_diseno/atomos/desvanecido_inferior.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

// Corte limpio de una zona desplazable contra un pie fijo: el desvanecido solo pinta
// máscara, no mueve ni cambia el tamaño del hijo.
Widget _montar({double alto = 32, double altoDelHijo = 400}) => Directionality(
  textDirection: TextDirection.ltr,
  child: Align(
    alignment: Alignment.topLeft,
    child: SizedBox(
      width: 200,
      height: 300,
      child: DesvanecidoInferior(
        alto: alto,
        child: SingleChildScrollView(child: SizedBox(height: altoDelHijo)),
      ),
    ),
  ),
);

void main() {
  testWidgets('correcto: enmascara el borde inferior sin alterar el tamaño', (
    tester,
  ) async {
    await tester.pumpWidget(_montar());
    final mascara = tester.widget<ShaderMask>(find.byType(ShaderMask));
    expect(mascara.blendMode, BlendMode.dstIn);
    expect(
      tester.getSize(find.byType(DesvanecidoInferior)),
      const Size(200, 300),
    );
  });

  testWidgets('límite: alto mayor que la zona o cero no revienta', (
    tester,
  ) async {
    await tester.pumpWidget(_montar(alto: 9999));
    expect(tester.takeException(), isNull);
    await tester.pumpWidget(_montar(alto: 0));
    expect(tester.takeException(), isNull);
  });

  testWidgets('inválido: sin alto disponible (0 × 0) no divide por cero', (
    tester,
  ) async {
    await tester.pumpWidget(
      const Directionality(
        textDirection: TextDirection.ltr,
        child: SizedBox.shrink(child: DesvanecidoInferior(child: SizedBox())),
      ),
    );
    expect(tester.takeException(), isNull);
  });
}
