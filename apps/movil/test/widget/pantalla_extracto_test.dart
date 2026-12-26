import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu13_consultar_saldo.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/cu15_emitir_extracto.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_extracto.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_del_extracto.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart' show InterceptorsWrapper;
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
// `Override` solo sale de `riverpod` (dependencia directa de flutter_riverpod).
// ignore: depend_on_referenced_packages
import 'package:riverpod/misc.dart' show Override;

import '../comun.dart';

Dinero _bob(String m) => Dinero(monto: m, moneda: DineroMonedaEnum.BOB);

void main() {
  final rango = DateTimeRange(
    start: DateTime(2026, 9, 1),
    end: DateTime(2026, 9, 30),
  );
  final parametros = ParametrosExtracto(
    cuentaId: 'c1',
    desde: rango.start,
    hasta: rango.end,
  );

  Future<void> montar(
    WidgetTester tester, {
    DateTimeRange? inicial,
    List<Override> overrides = const [],
  }) async {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      ProviderScope(
        // Riverpod 3 reintenta solo los proveedores que fallan: sin esto el error no llega.
        retry: (_, _) => null,
        overrides: overrides,
        child: MaterialApp(
          theme: temaDesde(Tokens.claro, Brightness.light),
          home: PantallaExtracto(cuentaId: 'c1', rangoInicial: inicial),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('sin período ofrece este mes, el pasado o elegir fechas', (
    tester,
  ) async {
    await montar(tester);
    expect(find.text('Elegí un período'), findsOneWidget);
    expect(find.text('Este mes'), findsOneWidget);
    expect(find.text('Mes pasado'), findsOneWidget);
    expect(find.text('Elegir fechas'), findsOneWidget);
  });

  testWidgets('con período: saldo al cierre, certificado y detalle por día', (
    tester,
  ) async {
    await montar(
      tester,
      inicial: rango,
      overrides: [
        extractoProvider(parametros).overrideWith(
          (ref) async => SalidaExtracto(
            cuentaBilleteraId: 'c1',
            desde: rango.start,
            hasta: rango.end,
            saldoFinal: _bob('1250.50'),
            cantidadMovimientos: 1,
            emitido: true,
          ),
        ),
        movimientosBilleteraProvider('c1').overrideWith(
          (ref) async => ListaMovimientosBilletera(
            cuentaId: 'c1',
            movimientos: [
              MovimientoBilletera(
                id: 'm1',
                sentido: MovimientoBilleteraSentidoEnum.CREDITO,
                monto: _bob('100.00'),
                saldoDisponiblePosterior: _bob('100.00'),
                saldoRetenidoPosterior: _bob('0.00'),
                glosa: 'Recarga de prueba',
                registradoEn: DateTime(2026, 9, 12, 10),
              ),
            ],
          ),
        ),
      ],
    );
    expect(find.text('Saldo al cierre del período'), findsWidgets);
    expect(find.text('Compartir certificado de saldo'), findsOneWidget);
    expect(find.text('Detalle del período'), findsOneWidget);
    expect(find.text('12 sep 2026'), findsOneWidget);
    expect(find.text('Recarga de prueba'), findsOneWidget);
    expect(find.text('Elegir otro período'), findsOneWidget);
  });

  Future<void> conExtracto(WidgetTester tester, {required bool emitido}) =>
      montar(
        tester,
        inicial: rango,
        overrides: [
          extractoProvider(parametros).overrideWith(
            (ref) async => SalidaExtracto(
              cuentaBilleteraId: 'c1',
              desde: rango.start,
              hasta: rango.end,
              saldoFinal: _bob('80.00'),
              cantidadMovimientos: 0,
              emitido: emitido,
            ),
          ),
          movimientosBilleteraProvider('c1').overrideWith(
            (ref) async =>
                ListaMovimientosBilletera(cuentaId: 'c1', movimientos: []),
          ),
        ],
      );

  testWidgets('un mes sin movimientos muestra su saldo y se puede descargar', (
    tester,
  ) async {
    await conExtracto(tester, emitido: true);
    expect(find.text('Saldo al cierre del período'), findsWidgets);
    expect(find.text('Descargar en PDF'), findsOneWidget);
    expect(find.text('Descargar en planilla'), findsOneWidget);
  });

  testWidgets('si los saldos no coinciden no muestra una cifra ni deja bajar', (
    tester,
  ) async {
    await conExtracto(tester, emitido: false);
    expect(find.textContaining('no coinciden'), findsOneWidget);
    expect(find.text('Descargar en PDF'), findsNothing);
    expect(find.text('Saldo al cierre del período'), findsNothing);
  });

  for (final (codigo, texto) in [
    ('AP-CU15-04', TextosDelExtracto.extractoRangoInvalido),
    ('AP-CU15-10', 'Todavía no tenías cuenta en esas fechas'),
  ]) {
    testWidgets('$codigo pide otras fechas y no ofrece reintentar', (t) async {
      await montar(
        t,
        inicial: rango,
        overrides: [
          extractoProvider(parametros).overrideWith(
            (ref) async =>
                throw ErrorDeApi(codigo: codigo, trazaId: 't', estado: 422),
          ),
        ],
      );
      expect(find.textContaining(texto), findsOneWidget);
      expect(find.text('Volver a intentar'), findsNothing);
      expect(find.text('Elegir otro período'), findsOneWidget);
    });
  }

  for (final (cuando, ahora, hasta) in [
    ('ya es mañana en el teléfono', '2026-12-26T01:30:00Z', '2026-12-25'),
    ('recién empieza el día en La Paz', '2026-12-26T04:00:00Z', '2026-12-26'),
    ('cambia el año', '2027-01-01T02:00:00Z', '2026-12-31'),
  ]) {
    testWidgets('«Este mes» termina hoy en La Paz: $cuando', (t) async {
      final pedidos = <Uri>[];
      final (:dio, adaptador: _) = dioSimulado();
      dio.interceptors.insert(
        0,
        InterceptorsWrapper(
          onRequest: (o, h) {
            pedidos.add(o.uri);
            h.next(o);
          },
        ),
      );
      await montar(
        t,
        overrides: [
          dioProvider.overrideWithValue(dio),
          relojDeSesionProvider.overrideWithValue(() => DateTime.parse(ahora)),
        ],
      );
      await t.tap(find.text('Este mes'));
      await t.pumpAndSettle();
      final q = pedidos.firstWhere((u) => u.path.endsWith('/extracto'));
      expect(q.queryParameters['hasta'], hasta);
      expect(q.queryParameters['desde'], '${hasta.substring(0, 7)}-01');
    });
  }

  // R2: el teléfono está siempre después de este «hoy», como quien vive al este de Bolivia de noche.
  // Sin `currentDate` el calendario abría en junio de 2021.
  testWidgets('el calendario abre en el mes de hoy en La Paz aunque en el '
      'teléfono ya sea otro día', (t) async {
    await montar(
      t,
      overrides: [
        relojDeSesionProvider.overrideWithValue(
          () => DateTime.parse('2026-06-16T02:39:00Z'),
        ),
      ],
    );
    await t.tap(find.text('Elegir fechas'));
    await t.pumpAndSettle();
    final calendario = t.widget<DateRangePickerDialog>(
      find.byType(DateRangePickerDialog),
    );
    expect(calendario.currentDate, DateTime(2026, 6, 15));
    expect(calendario.lastDate, DateTime(2026, 6, 15));
    expect(find.textContaining('June 2026'), findsOneWidget);
    expect(find.textContaining('2021'), findsNothing);
  });

  testWidgets('si el servidor falla, el error se puede reintentar', (
    tester,
  ) async {
    await montar(
      tester,
      inicial: rango,
      overrides: [
        extractoProvider(
          parametros,
        ).overrideWith((ref) async => throw Exception('caído')),
      ],
    );
    expect(find.text('Elegí un período'), findsNothing);
    expect(find.byType(EstadoError), findsOneWidget);
  });
}
