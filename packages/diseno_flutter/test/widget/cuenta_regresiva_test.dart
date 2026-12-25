import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H5.S2.M2 · la cuenta regresiva: cifra visible, anuncio por minuto, movimiento reducido y
/// aviso único al vencer.
void main() {
  final vence = DateTime.utc(2026, 12, 9, 12, 5, 0);
  var ahora = DateTime.utc(2026, 12, 9, 12, 0, 0);

  setUp(() => ahora = DateTime.utc(2026, 12, 9, 12, 0, 0));

  Widget montar({VoidCallback? alVencer, bool reducido = false}) => conTema(
    MediaQuery(
      data: MediaQueryData(disableAnimations: reducido),
      child: CuentaRegresiva(
        vence: vence,
        etiqueta: 'El QR vence en',
        ahora: () => ahora,
        alVencer: alVencer,
      ),
    ),
  );

  testWidgets('correcto: muestra mm:ss y baja cada segundo', (tester) async {
    await tester.pumpWidget(montar());
    expect(find.text('05:00'), findsOneWidget);
    ahora = ahora.add(const Duration(seconds: 1));
    await tester.pump(const Duration(seconds: 1));
    expect(find.text('04:59'), findsOneWidget);
  });

  testWidgets(
    'límite: a falta de menos de un minuto lo dice; en 0 avisa UNA vez',
    (tester) async {
      var avisos = 0;
      ahora = vence.subtract(const Duration(seconds: 2));
      await tester.pumpWidget(montar(alVencer: () => avisos++));
      expect(find.text('00:02'), findsOneWidget);
      expect(
        CuentaRegresiva.anuncio(const Duration(seconds: 2)),
        'Quedan menos de un minuto',
      );
      ahora = vence;
      await tester.pump(const Duration(seconds: 2));
      await tester.pump(const Duration(seconds: 2));
      expect(find.text('Venció'), findsOneWidget);
      expect(avisos, 1);
    },
  );

  testWidgets(
    'inválido: un vencimiento ya pasado nace vencido, sin cifra negativa',
    (tester) async {
      var avisos = 0;
      ahora = vence.add(const Duration(minutes: 3));
      await tester.pumpWidget(montar(alVencer: () => avisos++));
      await tester.pump();
      expect(find.text('Venció'), findsOneWidget);
      expect(find.textContaining('-'), findsNothing);
      expect(avisos, 1);
    },
  );

  testWidgets('movimiento reducido: sin cifra por segundo, texto aproximado', (
    tester,
  ) async {
    await tester.pumpWidget(montar(reducido: true));
    expect(find.text('Faltan 5 min'), findsOneWidget);
    expect(find.text('05:00'), findsNothing);
  });

  testWidgets(
    'lector de pantalla: la cifra no se lee, el anuncio es por minuto',
    (tester) async {
      final h = tester.ensureSemantics();
      await tester.pumpWidget(montar());
      expect(
        find.bySemanticsLabel('El QR vence en: Quedan 5 minutos'),
        findsOneWidget,
      );
      expect(find.bySemanticsLabel('05:00'), findsNothing);
      ahora = ahora.add(const Duration(seconds: 1));
      await tester.pump(const Duration(seconds: 1));
      // Un segundo después sigue siendo «5 minutos»: no hay anuncio nuevo por segundo.
      expect(
        find.bySemanticsLabel('El QR vence en: Quedan 5 minutos'),
        findsOneWidget,
      );
      h.dispose();
    },
  );

  test('anuncio y aproximado: bordes', () {
    expect(
      CuentaRegresiva.anuncio(const Duration(seconds: 60)),
      'Queda 1 minuto',
    );
    expect(CuentaRegresiva.anuncio(Duration.zero), 'El código venció');
    expect(CuentaRegresiva.reloj(const Duration(seconds: -5)), '00:00');
    expect(
      CuentaRegresiva.reloj(const Duration(minutes: 12, seconds: 7)),
      '12:07',
    );
  });
}
