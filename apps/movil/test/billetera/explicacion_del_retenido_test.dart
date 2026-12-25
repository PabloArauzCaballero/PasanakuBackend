import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/billetera/explicacion_del_retenido.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// UX-M-22: el retenido se explica (qué es, que no está disponible para otros pagos y
/// cuándo se libera); en cero no se dice nada. Montos sintéticos.
Future<void> _montar(WidgetTester tester, String monto) => tester.pumpWidget(
  MaterialApp(
    theme: temaDesde(Tokens.claro, Brightness.light),
    home: Scaffold(body: ExplicacionDelRetenido(monto: monto)),
  ),
);

void main() {
  testWidgets(
    'correcto: con retenido explica qué es y que no se usa para otros pagos',
    (tester) async {
      await _montar(tester, '150.00');
      expect(find.text(ExplicacionDelRetenido.texto), findsOneWidget);
      expect(
        find.textContaining('No está disponible para otros pagos'),
        findsOneWidget,
      );
    },
  );

  testWidgets('límite: retenido en cero no muestra nada', (tester) async {
    await _montar(tester, '0.00');
    expect(find.text(ExplicacionDelRetenido.texto), findsNothing);
  });

  test('límite: un centavo ya cuenta como retenido', () {
    expect(ExplicacionDelRetenido.aplica('0.01'), isTrue);
    expect(ExplicacionDelRetenido.aplica('0'), isFalse);
    expect(ExplicacionDelRetenido.aplica(' 0.00 '), isFalse);
  });
}
