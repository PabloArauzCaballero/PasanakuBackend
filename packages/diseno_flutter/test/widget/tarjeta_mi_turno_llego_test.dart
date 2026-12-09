import 'package:aportaya_diseno/organismos/tarjeta_mi_turno_llego.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

Widget _t({
  String monto = '2400.00',
  String? grupo,
  int? turno,
  bool ocultar = false,
}) => conTema(
  TarjetaMiTurnoLlego(
    monto: monto,
    moneda: 'BOB',
    grupo: grupo,
    turno: turno,
    ocultarImporte: ocultar,
  ),
);

/// H7.S2.M3: la tarjeta pinta lo que recibe y nada más.
void main() {
  testWidgets('correcto: título, grupo y turno, y el importe con su lectura', (
    t,
  ) async {
    final semantica = t.ensureSemantics();
    await t.pumpWidget(_t(grupo: 'Las Comadres', turno: 2));
    expect(find.text('Recibiste tu entrega'), findsOneWidget);
    expect(find.text('Las Comadres · turno 2'), findsOneWidget);
    expect(
      find.bySemanticsLabel(RegExp(r'Entrega recibida: Bs 2\.400,00')),
      findsOneWidget,
    );
    semantica.dispose();
  });

  testWidgets('límite: sin grupo ni turno no inventa ninguno', (t) async {
    await t.pumpWidget(_t());
    expect(find.textContaining('turno'), findsNothing);
    expect(find.textContaining('·'), findsNothing);
  });

  testWidgets('límite: un turno menor a 1 no se muestra', (t) async {
    await t.pumpWidget(_t(turno: 0));
    expect(find.textContaining('turno'), findsNothing);
  });

  testWidgets('límite: con el importe oculto no queda ninguna cifra', (
    t,
  ) async {
    final semantica = t.ensureSemantics();
    await t.pumpWidget(_t(ocultar: true));
    expect(find.text('Bs ••••••'), findsOneWidget);
    expect(find.textContaining('2.400'), findsNothing);
    expect(find.bySemanticsLabel(RegExp('importe oculto')), findsOneWidget);
    semantica.dispose();
  });

  testWidgets(
    'inválido: un importe fuera del contrato no se pinta como dinero',
    (t) async {
      await t.pumpWidget(_t(monto: '2,400'));
      expect(t.takeException(), isNotNull);
    },
  );

  testWidgets('límite: un grupo larguísimo en 320 dp no desborda', (t) async {
    t.view.physicalSize = const Size(320, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(_t(grupo: 'Pasanaku ' * 20, turno: 12));
    expect(t.takeException(), isNull);
  });

  for (final brillo in Brightness.values) {
    testWidgets('correcto: se arma en ${brillo.name}', (t) async {
      await t.pumpWidget(
        conTema(
          const TarjetaMiTurnoLlego(monto: '10.00', moneda: 'BOB'),
          brillo: brillo,
        ),
      );
      expect(find.byType(TarjetaMiTurnoLlego), findsOneWidget);
    });
  }
}
