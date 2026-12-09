import 'package:aportaya_diseno/organismos/tarjeta_mi_turno_llego.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/dominio/mi_cobro.dart';
import 'package:aportaya_movil/pantallas/pasanaku/cobro/pantalla_cobrar_mi_turno.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H7.S2.M3: «Mi turno llegó» solo aparece con la entrega ya ACREDITADA y con algo que recibir
/// (regla 91.3: nada se celebra antes de estar cobrado). Datos sintéticos.
MiCobro _cobro(String estado, {String neto = '2400.00'}) => MiCobro(
  grupoId: 'c6900000-0000-4000-8000-0000000000f1',
  turnoId: 'c6900000-0000-4000-8000-0000000000a1',
  turnoNumero: 3,
  entrega: MiEntrega(
    entregaId: 'c6900000-0000-4000-8000-0000000000b1',
    estado: estado,
    moneda: 'BOB',
    bruto: const Importe(monto: '2500.00', moneda: 'BOB'),
    deducciones: const [],
    totalDeducciones: const Importe(monto: '0.00', moneda: 'BOB'),
    neto: Importe(monto: neto, moneda: 'BOB'),
  ),
);

Future<void> _ver(WidgetTester t, MiCobro c) async {
  t.view.physicalSize = const Size(412, 1800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    conApp(
      Scaffold(
        body: SingleChildScrollView(
          child: VistaDelCobro(cobro: c, nombre: 'Pasanaku de prueba'),
        ),
      ),
      dio: dioSimulado().dio,
    ),
  );
  await t.pump();
}

void main() {
  testWidgets(
    'correcto: entregada con neto > 0 celebra con el neto del servidor',
    (t) async {
      await _ver(t, _cobro('ENTREGADA'));
      expect(find.byType(TarjetaMiTurnoLlego), findsOneWidget);
      expect(find.text('Recibiste tu entrega'), findsOneWidget);
      expect(find.text('Pasanaku de prueba · turno 3'), findsOneWidget);
      final tarjeta = t.widget<TarjetaMiTurnoLlego>(
        find.byType(TarjetaMiTurnoLlego),
      );
      expect(tarjeta.monto, '2400.00');
    },
  );

  testWidgets('límite: autorizada (todavía no cobrada) no celebra', (t) async {
    await _ver(t, _cobro('AUTORIZADA'));
    expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
  });

  testWidgets('límite: en desembolso (en camino al banco) no celebra', (
    t,
  ) async {
    await _ver(t, _cobro('EN_PROCESO_DESEMBOLSO'));
    expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
  });

  testWidgets(
    'inválido: entregada con neto cero no celebra una plata que no llegó',
    (t) async {
      await _ver(t, _cobro('ENTREGADA', neto: '0.00'));
      expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
    },
  );

  testWidgets('inválido: un estado desconocido no celebra', (t) async {
    await _ver(t, _cobro('ESTADO_RARO'));
    expect(find.byType(TarjetaMiTurnoLlego), findsNothing);
  });
}
