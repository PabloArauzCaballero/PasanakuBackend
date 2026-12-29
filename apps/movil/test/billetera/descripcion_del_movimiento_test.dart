import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/billetera/lista_de_movimientos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// La fila muestra la frase que manda el servidor, no la glosa del libro. Datos sintéticos.
MovimientoBilletera _movimiento({String? descripcion}) => MovimientoBilletera(
  id: 'm1',
  sentido: MovimientoBilleteraSentidoEnum.CREDITO,
  monto: Dinero(monto: '10.00', moneda: DineroMonedaEnum.BOB),
  saldoDisponiblePosterior: Dinero(
    monto: '10.00',
    moneda: DineroMonedaEnum.BOB,
  ),
  saldoRetenidoPosterior: Dinero(monto: '0.00', moneda: DineroMonedaEnum.BOB),
  glosa: 'Glosa del libro',
  descripcion: descripcion,
  registradoEn: DateTime.utc(2026, 10, 17, 12),
);

Future<void> _montar(WidgetTester t, MovimientoBilletera m) => t.pumpWidget(
  MaterialApp(
    theme: temaDesde(Tokens.claro, Brightness.light),
    home: Scaffold(body: FilaDeMovimiento(movimiento: m)),
  ),
);

void main() {
  testWidgets('correcto: se lee la frase del servidor', (t) async {
    await _montar(t, _movimiento(descripcion: 'Depósito a tu cuenta'));
    expect(find.text('Depósito a tu cuenta'), findsOneWidget);
    expect(find.text('Glosa del libro'), findsNothing);
  });

  testWidgets('límite: un servidor sin la frase deja la glosa ya limpia', (
    t,
  ) async {
    await _montar(t, _movimiento());
    expect(find.text('Glosa del libro'), findsOneWidget);
  });
}
