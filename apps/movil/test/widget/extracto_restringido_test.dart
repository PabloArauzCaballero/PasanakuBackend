import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu15_emitir_extracto.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_extracto.dart';
import 'package:aportaya_movil/pantallas/escritorio/tabla_de_movimientos.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

Widget _app(Widget hijo) =>
    MaterialApp(theme: temaDesde(Tokens.claro, Brightness.light), home: hijo);

void main() {
  testWidgets(
    'cuenta suspendida: manda a Soporte en vez de ofrecer reintentar',
    (tester) async {
      final rango = DateTimeRange(
        start: DateTime(2026, 9, 1),
        end: DateTime(2026, 9, 30),
      );
      await tester.pumpWidget(
        ProviderScope(
          retry: (_, _) => null,
          overrides: [
            extractoProvider(
              ParametrosExtracto(
                cuentaId: 'c1',
                desde: rango.start,
                hasta: rango.end,
              ),
            ).overrideWith(
              (ref) async => throw ErrorDeApi(
                codigo: 'AP-SEG-02',
                trazaId: 't',
                estado: 403,
              ),
            ),
          ],
          child: _app(PantallaExtracto(cuentaId: 'c1', rangoInicial: rango)),
        ),
      );
      await tester.pumpAndSettle();
      expect(find.textContaining('Pedíselo a Soporte'), findsOneWidget);
      expect(find.text('Reintentar'), findsNothing);
    },
  );

  testWidgets('en escritorio la fila se abre con el mouse y con el teclado', (
    tester,
  ) async {
    await tester.pumpWidget(
      ProviderScope(
        child: _app(
          Scaffold(
            body: TablaDeMovimientos(
              movimientos: [
                MovimientoBilletera(
                  id: 'm1',
                  sentido: MovimientoBilleteraSentidoEnum.CREDITO,
                  monto: Dinero(monto: '10.00', moneda: DineroMonedaEnum.BOB),
                  saldoDisponiblePosterior: Dinero(
                    monto: '10.00',
                    moneda: DineroMonedaEnum.BOB,
                  ),
                  saldoRetenidoPosterior: Dinero(
                    monto: '0.00',
                    moneda: DineroMonedaEnum.BOB,
                  ),
                  glosa: 'Recarga de prueba',
                  registradoEn: DateTime.utc(2026, 9, 12, 14),
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text('Recarga de prueba'));
    await tester.pumpAndSettle();
    expect(find.text('Pedir ayuda con este movimiento'), findsOneWidget);
    await tester.tapAt(const Offset(5, 5));
    await tester.pumpAndSettle();
    expect(find.text('Pedir ayuda con este movimiento'), findsNothing);

    await tester.sendKeyEvent(LogicalKeyboardKey.tab);
    await tester.sendKeyEvent(LogicalKeyboardKey.enter);
    await tester.pumpAndSettle();
    expect(find.text('Pedir ayuda con este movimiento'), findsOneWidget);
  });
}
