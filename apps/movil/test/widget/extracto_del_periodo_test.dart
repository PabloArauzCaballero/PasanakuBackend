import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu13_consultar_saldo.dart';
import 'package:aportaya_movil/dominio/cu15_emitir_extracto.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/billetera/lista_del_extracto.dart';
import 'package:aportaya_movil/pantallas/billetera/movimientos_del_periodo.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_extracto.dart';
import 'package:aportaya_movil/pantallas/billetera/tarjeta_de_extracto.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
// `Override` solo sale de `riverpod` (dependencia directa de flutter_riverpod).
// ignore: depend_on_referenced_packages
import 'package:riverpod/misc.dart' show Override;

Dinero _bob(String m) => Dinero(monto: m, moneda: DineroMonedaEnum.BOB);

MovimientoBilletera _mov(String id, DateTime cuando) => MovimientoBilletera(
  id: id,
  sentido: MovimientoBilleteraSentidoEnum.CREDITO,
  monto: _bob('10.00'),
  saldoDisponiblePosterior: _bob('0.00'),
  saldoRetenidoPosterior: _bob('0.00'),
  glosa: 'Glosa $id',
  registradoEn: cuando,
);

Widget _app(List<Override> overrides, Widget hijo) => ProviderScope(
  retry: (_, _) => null,
  overrides: overrides,
  child: MaterialApp(
    theme: temaDesde(Tokens.claro, Brightness.light),
    home: hijo,
  ),
);

void main() {
  final septiembre = DateTimeRange(
    start: DateTime(2026, 9, 1),
    end: DateTime(2026, 9, 30),
  );

  test('un pago de las 23:30 de La Paz es de ese día, no del siguiente', () {
    final dias = movimientosDelPeriodo(
      [_mov('m', DateTime.utc(2026, 10, 1, 3, 30))],
      desde: septiembre.start,
      hasta: septiembre.end,
    );
    expect(dias.single.dia, DateTime(2026, 9, 30));
  });

  test('el período admite 366 días contando los extremos, no más', () {
    final inicio = DateTime(2025, 1, 1);
    expect(
      periodoAdmitido(DateTimeRange(start: inicio, end: DateTime(2026, 1, 1))),
      isTrue,
    );
    expect(
      periodoAdmitido(DateTimeRange(start: inicio, end: DateTime(2026, 1, 2))),
      isFalse,
    );
  });

  test('los rechazos del extracto tienen texto propio', () {
    for (final codigo in ['AP-CU15-03', 'AP-CU15-04', 'AP-CU15-05']) {
      expect(tieneMensajePropio(codigo), isTrue, reason: codigo);
    }
  });

  testWidgets('un período que no se cargó no dice que no hubo movimientos', (
    tester,
  ) async {
    await tester.pumpWidget(
      _app(
        [
          movimientosBilleteraProvider('c1').overrideWith(
            (ref) async => ListaMovimientosBilletera(
              cuentaId: 'c1',
              movimientos: [
                for (var i = 0; i < 100; i++)
                  _mov('$i', DateTime.utc(2026, 11, 2)),
              ],
            ),
          ),
        ],
        Scaffold(
          body: ListaDelExtracto(
            cuentaId: 'c1',
            desde: septiembre.start,
            hasta: septiembre.end,
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('No cargamos los movimientos'), findsOneWidget);
    expect(find.textContaining('No hay movimientos'), findsNothing);
  });

  testWidgets('deslizar para recargar vuelve a pedir también el detalle', (
    tester,
  ) async {
    var lecturas = 0;
    final parametros = ParametrosExtracto(
      cuentaId: 'c1',
      desde: septiembre.start,
      hasta: septiembre.end,
    );
    await tester.pumpWidget(
      _app([
        extractoProvider(parametros).overrideWith(
          (ref) async => SalidaExtracto(
            cuentaBilleteraId: 'c1',
            desde: septiembre.start,
            hasta: septiembre.end,
            saldoFinal: _bob('10.00'),
            cantidadMovimientos: 0,
            emitido: true,
          ),
        ),
        movimientosBilleteraProvider('c1').overrideWith((ref) async {
          lecturas++;
          return ListaMovimientosBilletera(cuentaId: 'c1', movimientos: []);
        }),
      ], PantallaExtracto(cuentaId: 'c1', rangoInicial: septiembre)),
    );
    await tester.pumpAndSettle();
    final antes = lecturas;
    await tester.fling(
      find.byType(CustomScrollView).first,
      const Offset(0, 400),
      1000,
    );
    await tester.pumpAndSettle();
    expect(lecturas, greaterThan(antes));
  });

  testWidgets('el saldo al cierre dice que incluye lo retenido', (
    tester,
  ) async {
    await tester.pumpWidget(
      _app(
        [],
        TarjetaDeExtracto(
          desde: septiembre.start,
          hasta: septiembre.end,
          moneda: 'BOB',
          saldoFinal: '10.00',
        ),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('Incluye el saldo retenido'), findsOneWidget);
  });
}
