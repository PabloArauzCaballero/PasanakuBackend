import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart' show cotizacionDeRetiroJson;

/// «Simular carga» a la vista, sin tener que generar antes un QR. Corre con
/// `--dart-define=PAGOS_DE_PRUEBA=true`, como el resto de la suite; la prueba de que sin el define
/// no queda ni el texto en el binario está en `evidencia/bandera-web.txt`. DOBLE del servidor.
const _cuenta = '11111111-1111-4111-8111-111111111111';

void main() {
  late List<RequestOptions> pedidos;

  Future<void> montar(
    WidgetTester t,
    Widget pantalla, {
    bool pagosDePrueba = true,
    bool gratuita = true,
    String origen = 'PRUEBA',
    int cotizar = 200,
  }) async {
    t.view.physicalSize = const Size(412, 1800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    pedidos = [];
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          pedidos.add(o);
          h.next(o);
        },
      ),
    );
    final orden = recargaConQrVigente();
    (orden['cobroQr'] as Map)['origen'] = origen;
    final id = orden['ordenRecargaId'];
    var pagada = false;
    adaptador
      ..onGet(
        '/billetera/$_cuenta/saldo',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
        ),
      )
      ..onGet('/grupos/participaciones', (s) => s.reply(200, <Object>[]))
      ..onPost(
        '/billetera/cotizaciones',
        (s) => cotizar == 200
            ? s.reply(200, cotizacionDeRetiroJson(gratuita: gratuita))
            : s.reply(cotizar, {
                'codigo': 'AP-CU10-01',
                'mensaje': 'x',
                'trazaId': 't',
              }),
      )
      ..onPost('/billetera/recargas', (s) => s.reply(201, orden))
      ..onGet(
        '/billetera/recargas/$id',
        (s) => s.replyCallback(
          200,
          (_) => {...orden, 'estado': pagada ? 'ACREDITADA' : 'PENDIENTE'},
        ),
      )
      ..onPost(
        '/recargas-de-prueba/$id/pago',
        (s) => s.replyCallback(200, (_) {
          pagada = true;
          return {
            'ordenRecargaId': id,
            'transaccionId': '77777777-7777-4777-8777-777777777777',
            'saldoDespues': {'monto': '1290.00', 'moneda': 'BOB'},
          };
        }),
      );
    await t.pumpWidget(
      conApp(
        pantalla,
        dio: dio,
        pagosDePrueba: pagosDePrueba,
        movimientoReducido: true,
      ),
    );
    await asentar(t);
  }

  List<RequestOptions> post(String patron) => [
    for (final p in pedidos)
      if (p.method == 'POST' && RegExp(patron).hasMatch(p.path)) p,
  ];
  final simular = find.byKey(const ValueKey('simular-carga'));

  testWidgets(
    'correcto: rotulado como prueba, a la vista sin QR, y acredita por el camino real',
    (t) async {
      await montar(t, const PantallaRecargar(cuentaId: _cuenta));
      expect(find.text('Entorno de prueba'), findsOneWidget);
      expect(find.textContaining('No se mueve dinero real'), findsOneWidget);
      expect(find.text('Simular carga'), findsOneWidget);
      await teclearMonto(t, '50');
      await t.pump();
      await t.tap(simular);
      await t.tap(simular, warnIfMissed: false);
      await asentar(t);
      await asentar(t);
      final cotizaciones = post(r'/cotizaciones$');
      final ordenes = post(r'^/billetera/recargas$');
      final pagos = post(r'^/recargas-de-prueba/');
      expect(
        [cotizaciones.length, ordenes.length, pagos.length],
        [1, 1, 1],
        reason: 'doble toque: una sola carga',
      );
      expect(
        ordenes.single.headers['Idempotency-Key'],
        cotizaciones.single.headers['Idempotency-Key'],
      );
      expect(find.text('Tu recarga se acreditó.'), findsOneWidget);
      expect(find.text('Tu saldo ahora'), findsOneWidget);
      expect(find.textContaining('1.290,00'), findsOneWidget);
      await t.pumpWidget(const SizedBox());
    },
  );

  testWidgets(
    'límite: si tiene costo se detiene a mostrarlo y pide confirmar',
    (t) async {
      await montar(
        t,
        const PantallaRecargar(cuentaId: _cuenta),
        gratuita: false,
      );
      await teclearMonto(t, '50');
      await t.pump();
      await t.tap(simular);
      await asentar(t);
      expect(find.text('Comisión'), findsOneWidget);
      expect(post(r'^/billetera/recargas$'), isEmpty);
      await t.tap(find.text('Confirmar y simular'));
      await asentar(t);
      await asentar(t);
      expect(post(r'^/recargas-de-prueba/'), hasLength(1));
      await t.pumpWidget(const SizedBox());
    },
  );

  testWidgets('límite: sin monto está apagado y dice por qué', (t) async {
    await montar(t, const PantallaRecargar(cuentaId: _cuenta));
    await t.tap(simular, warnIfMissed: false);
    await asentar(t);
    expect(pedidos.where((p) => p.method == 'POST'), isEmpty);
    expect(find.text('Escribí cuánto querés cargar.'), findsWidgets);
  });

  testWidgets('inválido: un servidor con QR de banco no se simula: lo dice', (
    t,
  ) async {
    await montar(t, const PantallaRecargar(cuentaId: _cuenta), origen: 'BANCO');
    await teclearMonto(t, '50');
    await t.pump();
    await t.tap(simular);
    await asentar(t);
    expect(post(r'^/recargas-de-prueba/'), isEmpty);
    expect(
      find.textContaining('Este servidor no simula pagos'),
      findsOneWidget,
    );
    await t.pumpWidget(const SizedBox());
  });

  testWidgets('inválido: si cotizar se rechaza, el motivo y nada más', (
    t,
  ) async {
    await montar(t, const PantallaRecargar(cuentaId: _cuenta), cotizar: 422);
    await teclearMonto(t, '50');
    await t.pump();
    await t.tap(simular);
    await asentar(t);
    expect(find.textContaining('supera el límite de recarga'), findsOneWidget);
    expect(post(r'^/billetera/recargas$'), isEmpty);
  });

  for (final (nombre, pantalla) in [
    ('Cargar', const PantallaRecargar(cuentaId: _cuenta) as Widget),
    ('Inicio', const PantallaDeSaldo(cuentaId: _cuenta) as Widget),
  ]) {
    testWidgets(
      '$nombre: con la bandera se ve «Simular carga»; sin ella, nada',
      (t) async {
        await montar(t, pantalla);
        expect(find.text('Simular carga'), findsOneWidget);
        expect(find.text('Entorno de prueba'), findsOneWidget);
        await montar(t, const SizedBox(), pagosDePrueba: false);
        await montar(t, pantalla, pagosDePrueba: false);
        expect(find.text('Simular carga'), findsNothing);
        expect(find.text('Entorno de prueba'), findsNothing);
      },
    );
  }
}
