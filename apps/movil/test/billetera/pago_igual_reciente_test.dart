import 'dart:async';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/dominio/cu12_cobro_por_qr.dart';
import 'package:aportaya_movil/dominio/pago_igual_reciente.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_pagar_qr.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import '../rendimiento/red_simulada.dart' show sesionConUsuario;

/// H7.S2.M1 · la red que no depende del teléfono: antes de pagar se miran los movimientos propios
/// y, si ya salió uno por el mismo importe hace minutos, se pide confirmar que es otro. El
/// servidor es un DOBLE declarado que anota cada pago en el libro. Datos SINTÉTICOS.
const _cuenta = '334cc0fa-e284-49fa-82e3-7570015d12af';
const _qr = '51759af8-db57-446a-875d-dc16e2ccd3f6';
const _ana = 'b8000000-0000-4000-8000-0000000000a1';
final _contenido = 'PSNK1.${'a' * 22}.${'B' * 22}';

Map<String, dynamic> _bs(String m) => {'monto': m, 'moneda': 'BOB'};

String _cabeceraDate(DateTime d) {
  const meses = 'JanFebMarAprMayJunJulAugSepOctNovDec';
  String dos(int n) => '$n'.padLeft(2, '0');
  final mes = meses.substring((d.month - 1) * 3, d.month * 3);
  return 'Fri, ${dos(d.day)} $mes ${d.year} '
      '${dos(d.hour)}:${dos(d.minute)}:${dos(d.second)} GMT';
}

void main() {
  late Set<String> cobros;
  late List<Map<String, dynamic>> libro;
  late int lecturas;
  late bool libroCaido;
  late DateTime ahora;
  late Duration adelantoDelTelefono;
  Completer<void>? espera;

  setUp(() {
    cobros = {};
    libro = [];
    lecturas = 0;
    libroCaido = false;
    ahora = DateTime.utc(2026, 12, 25, 15);
    adelantoDelTelefono = Duration.zero;
    espera = null;
  });

  void anotar({
    Duration hace = Duration.zero,
    String monto = '45.00',
    String sentido = 'DEBITO',
    String moneda = 'BOB',
  }) => libro.add({
    'id': '00000000-0000-4000-8000-${'${libro.length}'.padLeft(12, '0')}',
    'saldoDisponiblePosterior': _bs('305.00'),
    'saldoRetenidoPosterior': _bs('0.00'),
    'sentido': sentido,
    'monto': {'monto': monto, 'moneda': moneda},
    'glosa': 'Pago en un negocio',
    'registradoEn': ahora.subtract(hace).toIso8601String(),
  });

  void pagos(RequestOptions o, RequestInterceptorHandler h) {
    if (cobros.add(o.headers['Idempotency-Key'] as String)) anotar();
    h.resolve(
      Response(
        requestOptions: o,
        statusCode: 201,
        data: {
          'transaccionId': '9be3b38c-85f5-4020-8e16-e3ac21d903ac',
          'qrId': _qr,
          'monto': _bs('45.00'),
          'destinatario': '****4321',
          'saldoDespues': _bs('305.00'),
          'pagadoEn': '2026-12-25T15:00:00Z',
        },
      ),
    );
  }

  Future<void> movimientos(
    RequestOptions o,
    RequestInterceptorHandler h,
  ) async {
    lecturas++;
    await espera?.future;
    if (libroCaido) {
      return h.reject(
        DioException.connectionError(requestOptions: o, reason: 'corte'),
        true,
      );
    }
    h.resolve(
      Response(
        requestOptions: o,
        statusCode: 200,
        headers: Headers.fromMap({
          'date': [_cabeceraDate(ahora)],
        }),
        data: {'cuentaId': _cuenta, 'movimientos': libro},
      ),
    );
  }

  Future<void> abrirLaApp(WidgetTester t) async {
    t.view.physicalSize = const Size(412, 1200);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) => switch (o.path) {
          '/billetera/qr/pagos' => pagos(o, h),
          '/billetera/$_cuenta/movimientos' => movimientos(o, h).ignore(),
          _ => h.next(o),
        },
      ),
    );
    conSegundoFactor(adaptador, ahora: ahora);
    adaptador
      ..onGet(
        '/billetera/cuentas/propia',
        (s) => s.reply(200, {
          'cuentaId': _cuenta,
          'moneda': 'BOB',
          'estado': 'ACTIVA',
        }),
      )
      ..onGet(
        '/billetera/$_cuenta/saldo',
        (s) => s.reply(200, {
          'cuentaId': _cuenta,
          'disponible': _bs('350.00'),
          'retenido': _bs('0.00'),
          'alCorteDe': '2026-12-25T12:00:00Z',
        }),
      )
      ..onPost(
        '/billetera/qr/lecturas',
        (s) => s.reply(200, {
          'qrId': _qr,
          'clase': 'INTERNO',
          'modalidad': 'DINAMICO',
          'destinatario': '****4321',
          'destinoDeConfirmacion': _qr,
          'monto': _bs('45.00'),
        }),
      );
    final sesion = await sesionConUsuario(_ana);
    await t.pumpWidget(
      KeyedSubtree(
        key: UniqueKey(),
        child: conApp(
          const PantallaPagarQr(),
          dio: dio,
          movimientoReducido: true,
          extra: [
            sesionProvider.overrideWithValue(sesion),
            ahoraProvider.overrideWithValue(
              () => ahora.add(adelantoDelTelefono),
            ),
          ],
        ),
      ),
    );
    ProviderScope.containerOf(
      t.element(find.byType(PantallaPagarQr)),
    ).read(qrPorPagarProvider.notifier).tomar(_contenido);
    await asentar(t);
  }

  Future<void> cerrarLaApp(WidgetTester t) async {
    await t.pumpWidget(const SizedBox.shrink());
    await t.pump();
  }

  final pagar = find.byKey(const ValueKey('pagar-qr'));

  Future<void> pagarConCodigo(WidgetTester t) async {
    await t.tap(pagar);
    await asentar(t);
    await escribirCodigo(t);
  }

  final aviso = find.text('¿Es otro pago?');

  testWidgets('correcto: sin pagos recientes va directo al código', (t) async {
    anotar(hace: const Duration(minutes: 11));
    anotar(hace: const Duration(minutes: 2), monto: '45.01');
    anotar(hace: const Duration(minutes: 2), sentido: 'CREDITO');
    anotar(hace: const Duration(minutes: 2), moneda: 'USD');
    await abrirLaApp(t);
    await pagarConCodigo(t);
    expect(aviso, findsNothing);
    expect(find.text('Pago hecho'), findsOneWidget);
    expect(cobros, hasLength(1));
  });

  testWidgets(
    'correcto: el pago salió y el teléfono perdió la marca → avisa antes de repetirlo; cancelar no paga',
    (t) async {
      await abrirLaApp(t);
      await pagarConCodigo(t);
      expect(cobros, hasLength(1));
      await cerrarLaApp(t);

      // Teléfono en blanco: es lo que deja matar el navegador a los 3 s de pedir el código.
      ahora = ahora.add(const Duration(minutes: 1));
      await abrirLaApp(t);
      await t.tap(pagar);
      await asentar(t);
      expect(aviso, findsOneWidget);
      expect(
        find.text('Ya salieron Bs 45,00 de tu billetera hace 1 minuto.'),
        findsOneWidget,
      );
      expect(find.text('Pago en un negocio'), findsOneWidget);
      await t.tap(find.text('Cancelar'));
      await asentar(t);
      expect(pagar, findsOneWidget);
      expect(find.byType(CampoOTP), findsNothing);
      expect(cobros, hasLength(1));

      await t.tap(pagar);
      await asentar(t);
      await t.tap(find.text('Sí, es otro pago'));
      await asentar(t);
      await escribirCodigo(t);
      expect(cobros, hasLength(2), reason: 'dijo que era otro');
    },
  );

  testWidgets('límite: a los 10 minutos justos todavía pregunta', (t) async {
    anotar(hace: const Duration(minutes: 10));
    await abrirLaApp(t);
    await t.tap(pagar);
    await asentar(t);
    expect(aviso, findsOneWidget);
  });

  for (final horas in [-5, 5]) {
    testWidgets(
      'límite: el reloj del teléfono corrido $horas h no esconde el pago',
      (t) async {
        adelantoDelTelefono = Duration(hours: horas);
        anotar(hace: const Duration(minutes: 3));
        await abrirLaApp(t);
        await t.tap(pagar);
        await asentar(t);
        expect(find.textContaining('hace 3 minutos'), findsOneWidget);
      },
    );
  }

  testWidgets('límite: doble toque mientras busca → una sola lectura', (
    t,
  ) async {
    await abrirLaApp(t);
    final antes = lecturas;
    espera = Completer();
    for (var i = 0; i < 2; i++) {
      await t.tap(pagar, warnIfMissed: false);
      await t.pump(const Duration(milliseconds: 100));
      await t.pump(const Duration(milliseconds: 100));
    }
    expect(lecturas, antes + 1);
    expect(find.byType(CampoOTP), findsNothing);
    espera!.complete();
    await asentar(t);
    expect(find.byType(CampoOTP), findsOneWidget);
  });

  testWidgets('inválido: no se pudo mirar → lo dice y no sigue sin permiso', (
    t,
  ) async {
    libroCaido = true;
    await abrirLaApp(t);
    await t.tap(pagar);
    await asentar(t);
    expect(find.text('No pudimos revisar tus movimientos'), findsOneWidget);
    expect(find.byType(CampoOTP), findsNothing);
    await t.tap(find.text('Seguir igual'));
    await asentar(t);
    expect(find.byType(CampoOTP), findsOneWidget);
  });

  test('horaDelServidor: correcta, ausente y mal formada', () {
    expect(
      horaDelServidor('Fri, 25 Dec 2026 03:33:48 GMT'),
      DateTime.utc(2026, 12, 25, 3, 33, 48),
    );
    expect(horaDelServidor(null), isNull);
    expect(horaDelServidor('Fri, 25 anF 2026 03:33:48 GMT'), isNull);
    expect(horaDelServidor('2026-12-25'), isNull);
  });
}
