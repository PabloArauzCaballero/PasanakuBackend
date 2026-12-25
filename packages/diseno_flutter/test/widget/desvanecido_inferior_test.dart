import 'package:aportaya_diseno/atomos/desvanecido_inferior.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

// Corte limpio de una zona desplazable contra un pie fijo: el desvanecido solo pinta
// máscara, no mueve ni cambia el tamaño del hijo.
Widget _montar({double alto = 32, double altoDelHijo = 400}) => conTema(
  pantallaEntera: true,
  Align(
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
      conTema(
        const SizedBox.shrink(child: DesvanecidoInferior(child: SizedBox())),
        pantallaEntera: true,
      ),
    );
    expect(tester.takeException(), isNull);
  });

  testWidgets(
    'DesvanecidoSiHayMas: tapa solo lo que falta, sin contar el aire',
    (t) async {
      // 200 de ventana; al final del contenido hay 24 de aire.
      Future<double> alto(double contenido) async {
        await t.pumpWidget(
          conTema(
            SizedBox(
              height: 200,
              child: DesvanecidoSiHayMas(
                key: ValueKey(contenido),
                alto: 24,
                aire: 24,
                child: SingleChildScrollView(
                  padding: const EdgeInsets.only(bottom: 24),
                  child: SizedBox(height: contenido, width: 50),
                ),
              ),
            ),
          ),
        );
        await t.pumpAndSettle();
        return t
            .widget<DesvanecidoInferior>(find.byType(DesvanecidoInferior))
            .alto;
      }

      expect(await alto(100), 0, reason: 'entra entero');
      expect(await alto(200), 0, reason: 'solo falta ver el aire');
      expect(await alto(210), 10);
      expect(await alto(400), 24, reason: 'tope');
      await t.drag(
        find.byType(SingleChildScrollView).last,
        const Offset(0, -400),
      );
      await t.pumpAndSettle();
      expect(
        t.widget<DesvanecidoInferior>(find.byType(DesvanecidoInferior)).alto,
        0,
        reason: 'ya se llegó al final',
      );
    },
  );
}
