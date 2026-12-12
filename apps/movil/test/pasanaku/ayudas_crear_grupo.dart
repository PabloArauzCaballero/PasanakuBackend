import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// «Crear grupo» es un asistente de tres pasos (H6.S2.M3): 0 nombre y aporte, 1 plan, 2
/// revisar y crear. Estas ayudas lo recorren con los botones reales de la pantalla.
Future<void> siguientePaso(WidgetTester tester, {int veces = 1}) async {
  for (var i = 0; i < veces; i += 1) {
    await tester.tap(find.widgetWithText(Boton, 'Continuar'));
    await asentar(tester);
  }
}

Future<void> pasoAnterior(WidgetTester tester) async {
  await tester.tap(find.widgetWithText(Boton, 'Volver al paso anterior'));
  await asentar(tester);
}
