import 'package:aportaya_diseno/atomos/rodillo_de_cifras.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _rodillo(String monto, {Duration? duracion}) => conTema(
  RodilloDeCifras(
    monto: monto,
    moneda: 'BOB',
    etiqueta: 'Saldo disponible',
    duracion: duracion ?? const Duration(milliseconds: 220),
  ),
);

/// Lo que se lee en reposo: los caracteres de las casillas, de izquierda a derecha.
String _leido(WidgetTester t) => t
    .widgetList<Text>(
      find.descendant(
        of: find.byType(RodilloDeCifras),
        matching: find.byType(Text),
      ),
    )
    .map((x) => x.data)
    .join();

void main() {
  group('RodilloDeCifras (H5.S2.M2)', () {
    testWidgets('correcto: en reposo se lee el importe real', (t) async {
      await t.pumpWidget(_rodillo('1240.50'));
      await t.pumpAndSettle();
      expect(_leido(t), 'Bs 1.240,50');
    });

    testWidgets('correcto: al cambiar el saldo gira y termina en el nuevo', (
      t,
    ) async {
      await t.pumpWidget(_rodillo('1240.50'));
      await t.pumpAndSettle();
      await t.pumpWidget(_rodillo('1250.75'));
      await t.pump(const Duration(milliseconds: 60));
      // A mitad de camino conviven la cifra que se va y la que llega.
      expect(find.text('4'), findsOneWidget);
      expect(find.text('5'), findsWidgets);
      await t.pumpAndSettle();
      expect(_leido(t), 'Bs 1.250,75');
    });

    testWidgets('correcto: el lector recibe el valor final, no el giro', (
      t,
    ) async {
      await t.pumpWidget(_rodillo('1240.50'));
      await t.pumpWidget(_rodillo('1250.75'));
      await t.pump(const Duration(milliseconds: 60));
      expect(
        find.bySemanticsLabel(RegExp('Saldo disponible.*1.250,75')),
        findsOneWidget,
      );
    });

    testWidgets('límite: mismo importe, ninguna casilla se mueve', (t) async {
      await t.pumpWidget(_rodillo('1240.50'));
      await t.pumpAndSettle();
      await t.pumpWidget(_rodillo('1240.50'));
      await t.pump(const Duration(milliseconds: 60));
      // Si alguna casilla girara, conviviría la cifra que se va con la que llega.
      expect(_leido(t), 'Bs 1.240,50');
    });

    testWidgets('límite: solo gira la cifra que cambió (alineado a la derecha)', (
      t,
    ) async {
      await t.pumpWidget(_rodillo('999.00'));
      await t.pumpAndSettle();
      await t.pumpWidget(_rodillo('1000.00'));
      await t.pump(const Duration(milliseconds: 60));
      // Los centavos «,00» no cambiaron: siguen siendo la misma casilla, sin duplicar.
      expect(find.text('0'), findsWidgets);
      await t.pumpAndSettle();
      expect(_leido(t), 'Bs 1.000,00');
    });

    testWidgets('límite: con reducir movimiento aparece de una vez', (t) async {
      Widget conReducido(String monto) => conTema(
        Builder(
          builder: (context) => MediaQuery(
            data: MediaQuery.of(context).copyWith(disableAnimations: true),
            child: RodilloDeCifras(monto: monto, moneda: 'BOB'),
          ),
        ),
      );
      await t.pumpWidget(conReducido('1240.50'));
      await t.pumpAndSettle();
      await t.pumpWidget(conReducido('1250.75'));
      await t.pump();
      // Un solo cuadro después: ya no queda la cifra vieja.
      expect(_leido(t), 'Bs 1.250,75');
    });

    testWidgets('inválido: un importe fuera del contrato se rechaza', (
      t,
    ) async {
      await t.pumpWidget(_rodillo('12,5'));
      expect(t.takeException(), isA<FormatException>());
    });

    testWidgets(
      'límite: con decimales discretos, solo los decimales se achican y no pierden cifras',
      (t) async {
        await t.pumpWidget(
          conTema(
            const RodilloDeCifras(
              monto: '1240.50',
              moneda: 'BOB',
              estilo: TextStyle(fontSize: 40),
              decimalesDiscretos: true,
            ),
          ),
        );
        await t.pumpAndSettle();
        expect(_leido(t), 'Bs 1.240,50');
        double tam(String c) => t
            .widgetList<Text>(
              find.descendant(
                of: find.byType(RodilloDeCifras),
                matching: find.text(c),
              ),
            )
            .first
            .style!
            .fontSize!;
        expect(tam('1'), 40);
        expect(tam('5'), closeTo(24, 0.001));
      },
    );
  });
}
