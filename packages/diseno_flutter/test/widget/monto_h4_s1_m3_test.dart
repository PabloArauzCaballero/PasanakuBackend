import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/monto_con_rodillo.dart';
import 'package:aportaya_diseno/atomos/monto_que_sube.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S1.M3: decimales discretos y rodillo. El texto nunca cambia, solo el aspecto.
void main() {
  String texto(WidgetTester t) =>
      t.widget<RichText>(find.byType(RichText).first).text.toPlainText();

  testWidgets(
    'Monto con decimales discretos: mismo texto, ,00 más chico y en text2',
    (tester) async {
      await tester.pumpWidget(
        conTema(
          const Monto(
            monto: '1240.50',
            moneda: 'BOB',
            decimalesDiscretos: true,
            estilo: TextStyle(fontSize: 40),
          ),
        ),
      );
      expect(texto(tester), formatearMonto(monto: '1240.50', moneda: 'BOB'));
      final raiz = tester.widget<RichText>(find.byType(RichText).first).text;
      TextSpan? decimales;
      raiz.visitChildren((s) {
        if (s is TextSpan && s.text == ',50') decimales = s;
        return true;
      });
      expect(decimales, isNotNull);
      expect(decimales!.text, ',50');
      expect(decimales!.style!.fontSize, 40 * 0.6);
      final ctx = tester.element(find.byType(Monto));
      expect(decimales!.style!.color, Tokens.of(ctx).text2);
    },
  );

  testWidgets('por defecto Monto no cambia (Text plano)', (tester) async {
    await tester.pumpWidget(
      conTema(const Monto(monto: '10.00', moneda: 'BOB')),
    );
    expect(find.text('Bs 10,00'), findsOneWidget);
  });

  testWidgets(
    'MontoQueSube con decimales discretos termina en el importe real',
    (tester) async {
      await tester.pumpWidget(
        conTema(
          const MontoQueSube(
            monto: '1240.00',
            moneda: 'BOB',
            decimalesDiscretos: true,
          ),
        ),
      );
      await tester.pumpAndSettle();
      expect(texto(tester), 'Bs 1.240,00');
    },
  );

  testWidgets('Rodillo: la lectura es el valor final y el texto es el real', (
    tester,
  ) async {
    Widget con(String m) =>
        conTema(MontoConRodillo(monto: m, moneda: 'BOB', etiqueta: 'Saldo'));
    await tester.pumpWidget(con('100.00'));
    expect(find.bySemanticsLabel('Saldo: Bs 100,00'), findsOneWidget);
    await tester.pumpWidget(con('105.00'));
    await tester.pump(const Duration(milliseconds: 10));
    // A mitad del giro, la semántica ya dice el valor final.
    expect(find.bySemanticsLabel('Saldo: Bs 105,00'), findsOneWidget);
    await tester.pumpAndSettle();
    final dig = tester
        .widgetList<Text>(find.byType(Text))
        .map((t) => t.data)
        .join();
    expect(dig, 'Bs 105,00');
  });

  testWidgets('Rodillo: solo gira el dígito que cambió', (tester) async {
    Widget con(String m) => conTema(MontoConRodillo(monto: m, moneda: 'BOB'));
    await tester.pumpWidget(con('100.00'));
    await tester.pumpWidget(con('105.00'));
    await tester.pump(const Duration(milliseconds: 10));
    // Dos Text en el dígito que cambia (saliente y entrante); los demás, uno.
    expect(find.text('5'), findsOneWidget);
    expect(find.text('0'), findsWidgets);
    expect(find.text('1'), findsOneWidget);
  });

  testWidgets('Rodillo con reducir movimiento: sin animación', (tester) async {
    Widget con(String m) => MediaQuery(
      data: const MediaQueryData(disableAnimations: true),
      child: conTema(MontoConRodillo(monto: m, moneda: 'BOB')),
    );
    await tester.pumpWidget(con('100.00'));
    await tester.pumpWidget(con('105.00'));
    expect(find.byType(AnimatedSwitcher), findsNothing);
  });
}
