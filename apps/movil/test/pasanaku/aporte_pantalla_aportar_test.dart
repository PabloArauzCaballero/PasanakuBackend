import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// R3-02, R3-12 y R3-16 en la pantalla «Aportar». La cuota se sirve con la forma REAL de
/// `ObligacionDelParticipante` (aportes.yaml 1.1.0) — por el cliente generado contra
/// `dioSimulado` (DOBLE declarado del servidor, regla 65) o por un doble del puerto que pasa
/// por el mismo mapeo. Datos SINTÉTICOS.
const _id = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _pago = '/aportes/obligaciones/$_id/pago-con-saldo';

Map<String, dynamic> _cuota({String monto = '500.00', String? estado}) => {
  'obligacionId': _id,
  'grupoId': '00000000-0000-4000-8000-0000000000f1',
  'periodoId': '00000000-0000-4000-8000-0000000000e1',
  'tipo': 'APORTE_PERIODICO',
  'pendiente': {'monto': monto, 'moneda': 'BOB'},
  'estado': estado ?? 'PENDIENTE',
  'vence': '2026-12-05',
};

void _conSaldo(DioAdapter a, String disponible) {
  a.onGet(
    '/billetera/cuentas/propia',
    (s) => s.reply(200, {
      'cuentaId': _cuenta,
      'moneda': 'BOB',
      'estado': 'ACTIVA',
    }),
    queryParameters: {'moneda': 'BOB'},
  );
  a.onGet(
    '/billetera/$_cuenta/saldo',
    (s) => s.reply(200, {
      'cuentaId': _cuenta,
      'disponible': {'monto': disponible, 'moneda': 'BOB'},
      'retenido': {'monto': '0.00', 'moneda': 'BOB'},
      'alCorteDe': '2026-12-02T12:00:00Z',
    }),
  );
}

Future<List<String>> _abrir(
  WidgetTester tester,
  Dio dio, {
  List<Override> extra = const [],
}) async {
  tester.view.physicalSize = const Size(1080, 2280);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final visitadas = <String>[];
  final enrutador = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (c, s) => const PantallaAportar(obligacionId: _id),
      ),
      GoRoute(
        path: '/billetera/recargar',
        name: 'billetera.recargar',
        builder: (c, s) {
          visitadas.add(s.uri.toString());
          return const Scaffold(body: Text('destino-recargar'));
        },
      ),
    ],
  );
  await tester.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        ...extra,
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  await asentar(tester);
  return visitadas;
}

Boton _cta(WidgetTester tester) => tester.widget<Boton>(
  find.byWidgetPredicate((w) => w is Boton && w.texto.startsWith('Aportar')),
);

void main() {
  group('R3-16 · saldo y etiqueta del pendiente', () {
    testWidgets(
      'correcto: «Te falta pagar», saldo y lo que queda, sin double',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(200, _cuota()),
        );
        _conSaldo(adaptador, '1200.10');
        await _abrir(tester, dio);
        expect(find.text('Te falta pagar'), findsOneWidget);
        expect(find.text('Lo fija el reglamento'), findsNothing);
        expect(find.text('Saldo disponible en tu billetera'), findsOneWidget);
        expect(
          find.text('Después de pagar te queda Bs 700,10'),
          findsOneWidget,
        );
        expect(find.text('Cargar saldo'), findsNothing);
        expect(_cta(tester).onPressed, isNotNull);
      },
    );

    testWidgets('límite: el saldo justo deja Bs 0,00 y deja pagar', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/aportes/obligaciones/$_id',
        (s) => s.reply(200, _cuota()),
      );
      _conSaldo(adaptador, '500.00');
      await _abrir(tester, dio);
      expect(find.text('Después de pagar te queda Bs 0,00'), findsOneWidget);
      expect(_cta(tester).onPressed, isNotNull);
    });

    testWidgets(
      'inválido: no alcanza → cuánto falta, «Recargar» y botón apagado',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(200, _cuota()),
        );
        _conSaldo(adaptador, '499.99');
        final visitadas = await _abrir(tester, dio);
        expect(
          find.text('Te faltan Bs 0,01 para pagar esta cuota'),
          findsOneWidget,
        );
        expect(_cta(tester).onPressed, isNull);
        expect(
          _cta(tester).motivoDeBloqueo,
          'No te alcanza el saldo para esta cuota',
        );
        await tester.tap(find.byKey(const ValueKey('recargar-para-la-cuota')));
        await asentar(tester);
        expect(visitadas, ['/billetera/recargar?cuenta=$_cuenta']);
      },
    );
  });

  group('R3-02 · sin dato no hay cuota', () {
    testWidgets(
      'inválido: sin `pendiente` → «No pudimos leer tu cuota» con reintento',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(200, _cuota()..remove('pendiente')),
        );
        await _abrir(tester, dio);
        expect(
          find.textContaining('Probá de nuevo en un momento'),
          findsOneWidget,
        );
        expect(find.text('Volver a intentar'), findsOneWidget);
        expect(find.textContaining('0,00'), findsNothing);
        expect(find.textContaining('Ya pagaste'), findsNothing);
        final b = tester.widget<Boton>(find.byType(Boton).last);
        expect(b.onPressed, isNull);
        expect(b.motivoDeBloqueo, 'No pudimos leer tu cuota');
      },
    );

    testWidgets('inválido: moneda fuera del contrato → falla de contrato', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/aportes/obligaciones/$_id',
        (s) => s.reply(200, {
          ..._cuota(),
          'pendiente': {'monto': '500.00', 'moneda': 'XXX'},
        }),
      );
      await _abrir(tester, dio);
      expect(
        find.textContaining('Probá de nuevo en un momento'),
        findsOneWidget,
      );
      expect(find.textContaining('500'), findsNothing);
    });

    testWidgets(
      'límite: pendiente 0,00 con estado PENDIENTE no dice «Ya pagaste»',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(200, _cuota(monto: '0.00')),
        );
        await _abrir(tester, dio);
        expect(find.textContaining('Ya pagaste'), findsNothing);
        final b = tester.widget<Boton>(find.byType(Boton).last);
        expect(b.onPressed, isNull);
        expect(b.motivoDeBloqueo, 'Esta cuota no tiene monto pendiente');
      },
    );

    testWidgets(
      'inválido: 404 del contrato → «No encontramos esa cuota», sin reintento',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(404, null),
        );
        await _abrir(tester, dio);
        expect(find.textContaining('No encontramos esa cuota'), findsWidgets);
        expect(find.textContaining('la lectura no existe'), findsNothing);
        expect(find.text('Volver a intentar'), findsNothing);
      },
    );
  });

  group('R3-12 · rechazos de regla sin «Volver a intentar»', () {
    testWidgets(
      'AP-CU21-01: explica, NO ofrece reintento, relee la cuota y apaga el botón',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        var lecturas = 0;
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(200, _cuota()),
        );
        dio.interceptors.add(
          InterceptorsWrapper(
            onRequest: (o, h) {
              if (o.method == 'GET' && o.path.endsWith('/obligaciones/$_id')) {
                lecturas++;
              }
              h.next(o);
            },
          ),
        );
        _conSaldo(adaptador, '900.00');
        adaptador.onPost(
          _pago,
          (s) => s.reply(422, {
            'codigo': 'AP-CU21-01',
            'mensaje': 'crudo',
            'detalle': {},
            'trazaId': 't',
          }),
        );
        await _abrir(tester, dio);
        final antes = lecturas;
        conSegundoFactor(adaptador);
        await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 500,00'));
        await asentar(tester);
        await escribirCodigo(tester);
        expect(
          find.textContaining('Esta cuota ya no se puede pagar'),
          findsOneWidget,
        );
        expect(find.text('Volver a intentar'), findsNothing);
        expect(lecturas, greaterThan(antes));
        final b = _cta(tester);
        expect(b.onPressed, isNull);
        expect(b.motivoDeBloqueo, 'Esta cuota no admite pagos ahora');
      },
    );

    testWidgets('límite: AP-CU21-07 es pasajero y sí ofrece reintento', (
      tester,
    ) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/aportes/obligaciones/$_id',
        (s) => s.reply(200, _cuota()),
      );
      _conSaldo(adaptador, '900.00');
      adaptador.onPost(
        _pago,
        (s) => s.reply(422, {'codigo': 'AP-CU21-07', 'trazaId': 't'}),
      );
      await _abrir(tester, dio);
      conSegundoFactor(adaptador);
      await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 500,00'));
      await asentar(tester);
      await escribirCodigo(tester);
      expect(find.text('Volver a intentar'), findsOneWidget);
    });

    testWidgets(
      'correcto: un 503 deja en duda y ofrece comprobar el mismo pago',
      (tester) async {
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/aportes/obligaciones/$_id',
          (s) => s.reply(200, _cuota()),
        );
        _conSaldo(adaptador, '900.00');
        adaptador.onPost(
          _pago,
          (s) => s.reply(503, {'codigo': 'AP-SIS-503', 'trazaId': 't'}),
        );
        await _abrir(tester, dio);
        conSegundoFactor(adaptador);
        await tester.tap(find.widgetWithText(Boton, 'Aportar Bs 500,00'));
        await asentar(tester);
        await escribirCodigo(tester);
        expect(find.text('No sabemos si tu pago salió'), findsOneWidget);
        expect(find.widgetWithText(Boton, 'Comprobar el pago'), findsOneWidget);
      },
    );
  });

  test(
    'el doble del puerto no inventa: estado PAGADO es la única «pagada»',
    () {
      final pagada = obligacionDesdeJson(
        _cuota(monto: '0.00', estado: 'PAGADO'),
      );
      final parcial = obligacionDesdeJson(
        _cuota(monto: '0.10', estado: 'PAGADO_PARCIAL'),
      );
      expect(pagada.pagada, isTrue);
      expect(parcial.pagada, isFalse);
      expect(parcial.pendiente.monto, '0.10');
      expect(
        parcial.estado,
        ObligacionDelParticipanteEstadoEnum.PAGADO_PARCIAL,
      );
      expect(puertoDeObligacionesProvider, isNotNull);
    },
  );
}
