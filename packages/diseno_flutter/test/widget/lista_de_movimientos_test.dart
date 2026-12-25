import 'package:aportaya_diseno/moleculas/tipo_de_movimiento.dart';
import 'package:aportaya_diseno/organismos/lista_de_movimientos.dart';
import 'package:aportaya_diseno/organismos/movimiento.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S3.M2: encabezados de día fijos al desplazar.
void main() {
  List<Movimiento> datos({int dias = 3, int porDia = 8}) => [
    for (var d = 0; d < dias; d += 1)
      for (var i = 0; i < porDia; i += 1)
        (
          fechaIso: '2026-10-${(20 - d).toString().padLeft(2, '0')}T10:0$i:00Z',
          tipo: TipoDeMovimiento.aporte,
          concepto: 'Aporte d$d-$i',
          monto: '-10.00',
          saldoCorrido: i == 0 ? '500.00' : null,
          pendiente: false,
        ),
  ];

  Widget lista(List<Movimiento> m, {double escala = 1}) => conTema(
    SizedBox(
      height: 500,
      child: ListaDeMovimientos(movimientos: m, moneda: 'BOB'),
    ),
    escala: escala,
  );

  testWidgets('agrupa por día, el más reciente primero, con su neto', (
    tester,
  ) async {
    await tester.pumpWidget(lista(datos()));
    expect(find.text('20 oct 2026'), findsWidgets);
    expect(find.text('Neto '), findsWidgets);
    expect(ListaDeMovimientos.neto(['-10.00', '-10.00', '5.50']), '-14.50');
  });

  testWidgets('el encabezado del día queda fijo arriba al desplazar', (
    tester,
  ) async {
    await tester.pumpWidget(lista(datos()));
    final antes = tester.getTopLeft(find.text('20 oct 2026').first).dy;
    // Baja dentro del primer día: sus filas ya pasaron por debajo del encabezado.
    await tester.drag(find.byType(CustomScrollView), const Offset(0, -200));
    await tester.pump();
    final despues = tester.getTopLeft(find.text('20 oct 2026').first).dy;
    expect(despues, closeTo(antes, 1));
  });

  testWidgets('al pasar al día siguiente, su encabezado toma el lugar', (
    tester,
  ) async {
    await tester.pumpWidget(lista(datos()));
    await tester.drag(find.byType(CustomScrollView), const Offset(0, -700));
    await tester.pump();
    expect(find.text('19 oct 2026'), findsWidgets);
    expect(find.text('20 oct 2026'), findsNothing);
  });

  testWidgets('cada encabezado es un encabezado para el lector de pantalla', (
    tester,
  ) async {
    final h = tester.ensureSemantics();
    await tester.pumpWidget(lista(datos()));
    expect(
      tester.getSemantics(find.text('20 oct 2026').first),
      isSemantics(isHeader: true),
    );
    h.dispose();
  });

  testWidgets('con texto al 200 % el encabezado crece y no desborda', (
    tester,
  ) async {
    await tester.pumpWidget(lista(datos(), escala: 2));
    expect(tester.takeException(), isNull);
  });

  testWidgets('lista vacía: no falla', (tester) async {
    await tester.pumpWidget(lista(const []));
    expect(tester.takeException(), isNull);
  });
}
