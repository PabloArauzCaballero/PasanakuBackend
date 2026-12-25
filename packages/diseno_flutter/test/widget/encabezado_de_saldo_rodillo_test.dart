import 'package:aportaya_diseno/atomos/rodillo_de_cifras.dart';
import 'package:aportaya_diseno/organismos/encabezado_de_saldo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _saldo(String monto, {bool reducir = false}) => conTema(
  Builder(
    builder: (context) => MediaQuery(
      data: MediaQuery.of(context).copyWith(disableAnimations: reducir),
      child: EncabezadoDeSaldo(
        etiqueta: 'Disponible',
        etiquetaHablada: 'Saldo disponible',
        monto: monto,
        moneda: 'BOB',
      ),
    ),
  ),
);

/// Lo que se lee en reposo: los caracteres de las casillas del rodillo, de izquierda a derecha.
String _leido(WidgetTester t) => t
    .widgetList<Text>(
      find.descendant(
        of: find.byType(RodilloDeCifras),
        matching: find.byType(Text),
      ),
    )
    .map((x) => x.data)
    .join();

final _final = RegExp(r'^Saldo disponible: Bs 1\.290,50$');

/// H5.S2.M2: la cifra de la tarjeta héroe es un rodillo; al refrescar con otro saldo gira
/// solo lo que cambió y en reposo se lee el importe real.
void main() {
  testWidgets('correcto: la cifra del héroe es un rodillo con el saldo real', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await tester.pumpWidget(_saldo('1240.00'));
    await tester.pumpAndSettle();
    expect(find.byType(RodilloDeCifras), findsOneWidget);
    expect(
      find.bySemanticsLabel(RegExp(r'^Saldo disponible: Bs 1\.240,00$')),
      findsOneWidget,
    );
    semantica.dispose();
  });

  testWidgets('correcto: al refrescar con otro saldo termina en el nuevo', (
    tester,
  ) async {
    final semantica = tester.ensureSemantics();
    await tester.pumpWidget(_saldo('1240.00'));
    await tester.pumpAndSettle();
    await tester.pumpWidget(_saldo('1290.50'));
    // El lector ya anuncia el valor final antes de que termine el giro.
    expect(find.bySemanticsLabel(_final), findsOneWidget);
    await tester.pumpAndSettle();
    expect(_leido(tester), 'Bs 1.290,50');
    semantica.dispose();
  });

  testWidgets('límite: mismo saldo al refrescar, ninguna casilla gira', (
    tester,
  ) async {
    await tester.pumpWidget(_saldo('1240.00'));
    await tester.pumpAndSettle();
    await tester.pumpWidget(_saldo('1240.00'));
    await tester.pump(const Duration(milliseconds: 60));
    expect(_leido(tester), 'Bs 1.240,00');
  });

  testWidgets('límite: con reducir movimiento aparece de una vez', (
    tester,
  ) async {
    await tester.pumpWidget(_saldo('1240.00', reducir: true));
    await tester.pumpAndSettle();
    await tester.pumpWidget(_saldo('1290.50', reducir: true));
    await tester.pump();
    expect(_leido(tester), 'Bs 1.290,50');
  });

  testWidgets(
    'inválido: un importe fuera del contrato no se pinta como saldo',
    (tester) async {
      await tester.pumpWidget(_saldo('12,40'));
      expect(tester.takeException(), isNotNull);
    },
  );
}
