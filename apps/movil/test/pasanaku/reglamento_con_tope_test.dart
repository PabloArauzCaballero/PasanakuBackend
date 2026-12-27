import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';

/// H1.S2.M4 · el tope que fijó el grupo se lee en el reglamento antes de unirse. El texto lo escribe el
/// servidor (`TextoDelReglamento`) y se firma por su hash: la app lo muestra entero, sin cambiarle nada.
const _codigo =
    '12345678-1234-4234-8234-123456789abc.'
    '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';

const _reglamento =
    'Reglamento de Los del barrio.\n'
    'Aporte: BOB 200.00 por periodo, mensual, dia 5.\n'
    'Participantes: 10. Cada uno cobra una vez.\n'
    'Fondo de cada periodo: BOB 2000.00.\n'
    'Recargo por mora: como maximo BOB 35.50 por cuota.\n';

void main() {
  for (final letra in [1.0, 2.0]) {
    testWidgets('el tope se lee antes de poder unirse (letra ×$letra)', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(360, 740);
      tester.view.devicePixelRatio = 1;
      tester.platformDispatcher.textScaleFactorTestValue = letra;
      addTearDown(tester.view.reset);
      addTearDown(tester.platformDispatcher.clearAllTestValues);
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/grupos/invitaciones/enlace/consultar',
        (s) => s.reply(200, {
          'grupoId': '11111111-1111-4111-8111-111111111111',
          'nombre': 'Los del barrio',
          'montoAporte': '200.00',
          'moneda': 'BOB',
          'periodicidad': 'MENSUAL',
          'reglamento': _reglamento,
          'hashReglamento': 'a' * 64,
        }),
        data: Matchers.any,
      );
      final sesion = await sesionActivaDePrueba();
      addTearDown(sesion.dispose);
      await tester.pumpWidget(
        conApp(
          const PantallaUnirse(codigo: _codigo),
          dio: dio,
          extra: [sesionProvider.overrideWithValue(sesion)],
        ),
      );
      await asentar(tester);

      final texto = find.text(_reglamento);
      await tester.ensureVisible(texto);
      final parrafo = tester.renderObject<RenderParagraph>(
        find.descendant(of: texto, matching: find.byType(RichText)),
      );
      expect(parrafo.didExceedMaxLines, isFalse);
      expect(
        tester
            .widget<Boton>(find.widgetWithText(Boton, 'Unirme al grupo'))
            .onPressed,
        isNull,
        reason: 'primero se lee y se acepta el reglamento',
      );
      expect(tester.takeException(), isNull);
    });
  }
}
