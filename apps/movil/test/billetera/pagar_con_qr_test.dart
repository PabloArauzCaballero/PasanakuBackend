import 'dart:convert';

import 'package:aportaya_movil/dominio/cu12_cobro_por_qr.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_pagar_qr.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// CU-12 · pagar el QR de un negocio, contra un DOBLE declarado de `nucleo-financiero` 3.0.0
/// y del segundo factor de `identidad` (regla 65). Lo que más importa: se ve a quién y cuánto antes de autorizar, y nunca se paga
/// dos veces. Datos SINTÉTICOS.
const _cuenta = '334cc0fa-e284-49fa-82e3-7570015d12af';
const _destino = '7d7d7d7d-1111-4111-8111-7d7d7d7d7d7d';
const _qr = '51759af8-db57-446a-875d-dc16e2ccd3f6';
final _contenido = 'PSNK1.${'a' * 22}.${'B' * 22}';

Map<String, dynamic> _bs(String m) => {'monto': m, 'moneda': 'BOB'};

Map<String, dynamic> _leido({
  String? monto = '45.00',
  String? negocio = 'Pollos Doña Rosa',
  DateTime? expira,
}) => {
  'qrId': _qr,
  'clase': 'INTERNO',
  'modalidad': monto == null ? 'ESTATICO' : 'DINAMICO',
  'destinatario': '****4321',
  'destinoDeConfirmacion': _destino,
  'monto': ?(monto == null ? null : _bs(monto)),
  'negocio': ?(negocio == null ? null : {'socioId': _qr, 'nombre': negocio}),
  'concepto': 'Almuerzo',
  'expiraEn': ?expira?.toUtc().toIso8601String(),
};

Map<String, dynamic> _pagado({String monto = '45.00'}) => {
  'transaccionId': '9be3b38c-85f5-4020-8e16-e3ac21d903ac',
  'qrId': _qr,
  'monto': _bs(monto),
  'destinatario': '****4321',
  'negocio': {'socioId': _qr, 'nombre': 'Pollos Doña Rosa'},
  'concepto': 'Almuerzo',
  'saldoDespues': _bs('305.00'),
  'pagadoEn': '2026-12-25T14:05:00Z',
};

class _Banco {
  _Banco(this.tester);
  final WidgetTester tester;
  final pagos = <({Map<String, dynamic> cuerpo, String? clave})>[];
  final lecturas = <Map<String, dynamic>>[];
  final desafios = <({Map<String, dynamic> ligadura, String? clave})>[];
  int saldosLeidos = 0;

  /// Cuántos pagos se corta la red antes de responder.
  int cortes = 0;

  /// Lo que responden los pagos siguientes, en orden, antes de la respuesta normal.
  final antes = <(int, String)>[];
  String disponible = '350.00';
  late DioAdapter adaptador;

  Future<void> montar({
    Map<String, dynamic>? leido,
    (int, Map<String, dynamic>)? rechazoAlLeer,
    (int, Map<String, dynamic>)? respuesta,
    bool conQr = true,
    List<String> rechazosDelCodigo = const [],
  }) async {
    tester.view.physicalSize = const Size(412, 1600);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final d = dioSimulado();
    adaptador = d.adaptador;
    Map<String, dynamic> json(Object? o) =>
        Map<String, dynamic>.from((o is String ? jsonDecode(o) : o) as Map);
    d.dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path.endsWith('/saldo')) saldosLeidos++;
          if (o.path == '/billetera/qr/lecturas') lecturas.add(json(o.data));
          if (o.path == '/sesiones/desafios') {
            final cuerpo = json(o.data);
            expect(cuerpo['proposito'], 'PAGO_QR');
            desafios.add((
              ligadura: json(cuerpo['ligadura']),
              clave: o.headers['Idempotency-Key'] as String?,
            ));
          }
          if (o.path == '/billetera/qr/pagos') {
            pagos.add((
              cuerpo: json(o.data),
              clave: o.headers['Idempotency-Key'] as String?,
            ));
            if (cortes > 0) {
              cortes--;
              return h.reject(
                DioException.connectionError(
                  requestOptions: o,
                  reason: 'corte del doble',
                ),
                true,
              );
            }
          }
          if (o.path == '/billetera/qr/pagos' && antes.isNotEmpty) {
            final (estado, codigo) = antes.removeAt(0);
            return h.reject(
              DioException.badResponse(
                statusCode: estado,
                requestOptions: o,
                response: Response(
                  requestOptions: o,
                  statusCode: estado,
                  data: _error(codigo),
                ),
              ),
              true,
            );
          }
          h.next(o);
        },
      ),
    );
    conSegundoFactor(adaptador, rechazos: rechazosDelCodigo);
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
        (s) => s.replyCallback(
          200,
          (_) => {
            'cuentaId': _cuenta,
            'disponible': _bs(disponible),
            'retenido': _bs('0.00'),
            'alCorteDe': '2026-12-25T12:00:00Z',
          },
        ),
      )
      ..onPost(
        '/billetera/qr/lecturas',
        (s) => rechazoAlLeer == null
            ? s.reply(200, leido ?? _leido())
            : s.reply(rechazoAlLeer.$1, rechazoAlLeer.$2),
      )
      ..onPost(
        '/billetera/qr/pagos',
        (s) => respuesta == null
            ? s.reply(201, _pagado())
            : s.reply(respuesta.$1, respuesta.$2),
      );
    await tester.pumpWidget(
      conApp(const PantallaPagarQr(), dio: d.dio, movimientoReducido: true),
    );
    if (conQr) {
      ProviderScope.containerOf(
        tester.element(find.byType(PantallaPagarQr)),
      ).read(qrPorPagarProvider.notifier).tomar(_contenido);
    }
    await asentar(tester);
  }

  /// Tocar «Pagar» y confirmar con el código.
  Future<void> pagar() async {
    await tester.tap(boton);
    await asentar(tester);
    await escribirCodigo(tester);
  }

  Finder get boton => find.byKey(const ValueKey('pagar-qr'));
  bool get apagado =>
      tester
          .widget<FilledButton>(
            find.descendant(of: boton, matching: find.byType(FilledButton)),
          )
          .onPressed ==
      null;
}

Map<String, dynamic> _error(String codigo) => {
  'codigo': codigo,
  'mensaje': 'texto crudo del servidor',
  'trazaId': 'traza-qr',
};

void main() {
  testWidgets(
    'correcto: negocio e importe antes de autorizar; paga una vez; comprobante y saldo releído',
    (t) async {
      final b = _Banco(t);
      await b.montar();
      expect(b.lecturas.single, {'contenido': _contenido});
      expect(find.text('Pollos Doña Rosa'), findsOneWidget);
      expect(find.text('Cuenta ****4321\nAlmuerzo'), findsOneWidget);
      expect(find.text('Pagar Bs 45,00'), findsOneWidget);
      expect(b.pagos, isEmpty, reason: 'leer el QR no paga');
      final antes = b.saldosLeidos;

      await t.tap(b.boton);
      await t.tap(b.boton, warnIfMissed: false);
      await asentar(t);
      expect(b.desafios, hasLength(1), reason: 'doble toque');
      expect(b.pagos, isEmpty, reason: 'sin el código no se paga');
      // A quién y cuánto siguen a la vista donde se autoriza.
      expect(find.text('Confirmá este pago'), findsOneWidget);
      expect(
        find.text('Le pagás a Pollos Doña Rosa · ****4321'),
        findsOneWidget,
      );
      expect(find.text('Bs 45,00'), findsOneWidget);
      await escribirCodigo(t);

      expect(b.pagos, hasLength(1));
      expect(b.pagos.single.cuerpo, {
        'contenido': _contenido,
        'cuentaOrigenId': _cuenta,
        'monto': _bs('45.00'),
        'evidenciaMfa': evidenciaDePrueba,
      });
      // El código se ligó a ESTE pago: billetera, QR, importe y la misma clave con que se envió.
      expect(b.pagos.single.clave, isNotNull);
      expect(b.desafios.single.ligadura, {
        'cuentaBilleteraId': _cuenta,
        'instrumentoDestinoId': _destino,
        'monto': '45.00',
        'moneda': 'BOB',
        'claveIdempotencia': b.pagos.single.clave,
      });
      expect(find.text('Pago hecho'), findsOneWidget);
      expect(find.text('Le pagaste a Pollos Doña Rosa'), findsOneWidget);
      expect(find.text('Bs 305,00'), findsOneWidget);
      expect(find.text('9be3b38c-85f5-4020-8e16-e3ac21d903ac'), findsOneWidget);
      expect(b.boton, findsNothing);
      expect(b.saldosLeidos, greaterThanOrEqualTo(antes));
    },
  );

  testWidgets(
    'límite: QR sin importe → lo escribe y el botón lleva ese importe',
    (t) async {
      final b = _Banco(t);
      await b.montar(
        leido: _leido(monto: null),
        respuesta: (201, _pagado(monto: '12.50')),
      );
      expect(b.apagado, isTrue);
      // A quién, junto al botón: la tarjeta de arriba puede haber quedado fuera de la vista.
      expect(find.textContaining('Le pagás a '), findsOneWidget);
      await teclearMonto(t, '12,50');
      await t.pump();
      expect(find.text('Pagar Bs 12,50'), findsOneWidget);
      await b.pagar();
      expect(b.desafios.single.ligadura['monto'], '12.50');
      expect(b.pagos.single.cuerpo['monto'], _bs('12.50'));
    },
  );

  testWidgets('límite: QR sin importe y cero escrito no se puede pagar', (
    t,
  ) async {
    final b = _Banco(t);
    await b.montar(leido: _leido(monto: null));
    await teclearMonto(t, '0');
    await t.pump();
    expect(b.apagado, isTrue);
  });

  testWidgets('límite: justo el saldo alcanza; un centavo menos, no', (
    t,
  ) async {
    final b = _Banco(t)..disponible = '45.00';
    await b.montar();
    expect(b.apagado, isFalse);
    expect(find.textContaining('te queda Bs\u00a00,00'), findsOneWidget);
  });

  testWidgets('límite: sin saldo dice cuánto falta y ofrece cargar', (t) async {
    final b = _Banco(t)..disponible = '44.99';
    await b.montar();
    expect(b.apagado, isTrue);
    expect(find.textContaining('Te faltan Bs\u00a00,01'), findsOneWidget);
    expect(find.text('Cargar saldo'), findsOneWidget);
  });

  testWidgets(
    'límite: el QR de una persona (sin negocio) lo dice, no inventa un nombre',
    (t) async {
      final b = _Banco(t);
      await b.montar(leido: _leido(negocio: null));
      expect(find.text('Cobro sin nombre'), findsWidgets);
      expect(find.textContaining('Preguntale a quien cobra'), findsOneWidget);
    },
  );

  testWidgets('límite: vence en pantalla → no se puede pagar', (t) async {
    final b = _Banco(t);
    await b.montar(
      leido: _leido(
        expira: DateTime.now().subtract(const Duration(seconds: 1)),
      ),
    );
    expect(find.text('Este cobro venció'), findsOneWidget);
    expect(b.boton, findsNothing);
    expect(b.pagos, isEmpty);
  });

  testWidgets(
    'inválido: se corta al pagar → queda en duda; comprobar repite la MISMA clave',
    (t) async {
      final b = _Banco(t)..cortes = 1;
      await b.montar();
      await b.pagar();
      expect(find.text('No sabemos si el pago salió'), findsOneWidget);
      expect(find.text('Pago hecho'), findsNothing);
      // El primer intento pudo haber salido: aunque el saldo ya no alcance, se puede comprobar.
      b.disponible = '0.00';
      await t.tap(find.text('Comprobar el pago'));
      await asentar(t);
      expect(b.pagos, hasLength(2));
      expect(b.pagos[1].clave, b.pagos[0].clave);
      expect(b.pagos[1].cuerpo, b.pagos[0].cuerpo);
      expect(b.desafios, hasLength(1), reason: 'comprobar no pide otro código');
      expect(find.text('Pago hecho'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: rechazo del negocio → «no se hizo», sin el texto crudo',
    (t) async {
      final b = _Banco(t);
      await b.montar(respuesta: (422, _error('AP-CU12-13')));
      await b.pagar();
      expect(find.text('El pago no se hizo'), findsOneWidget);
      expect(
        find.textContaining('no está habilitado para cobrar'),
        findsOneWidget,
      );
      expect(find.textContaining('texto crudo'), findsNothing);
      // Un rechazo no movió nada: otro intento es otra operación.
      await b.pagar();
      expect(
        b.desafios,
        hasLength(2),
        reason: 'la evidencia anterior se gastó',
      );
      expect(b.pagos[1].clave, isNot(b.pagos[0].clave));
    },
  );

  testWidgets(
    'inválido: el servidor no reconoce el QR → motivo y escanear otro',
    (t) async {
      final b = _Banco(t);
      await b.montar(rechazoAlLeer: (422, _error('AP-CU12-09')));
      expect(find.textContaining('Ese QR ya se usó'), findsOneWidget);
      expect(find.text('Escanear otro QR'), findsOneWidget);
      expect(b.boton, findsNothing);
    },
  );

  testWidgets('inválido: sin ningún QR tomado, orienta en vez de fallar', (
    t,
  ) async {
    final b = _Banco(t);
    await b.montar(conQr: false);
    expect(find.text('Escaneá el QR del negocio'), findsOneWidget);
    expect(b.lecturas, isEmpty);
  });

  testWidgets(
    'límite: volver sin pagar conserva el importe; con otro importe, otro código y otra clave',
    (t) async {
      final b = _Banco(t);
      await b.montar(
        leido: _leido(monto: null),
        respuesta: (201, _pagado(monto: '12.50')),
      );
      await teclearMonto(t, '12');
      await t.pump();
      await t.tap(b.boton);
      await asentar(t);
      await t.tap(find.text('Volver sin pagar'));
      await asentar(t);
      expect(b.pagos, isEmpty);
      expect(find.text('Pagar Bs 12,00'), findsOneWidget);
      await teclearMonto(t, ',5');
      await t.pump();
      expect(find.text('Pagar Bs 12,50'), findsOneWidget);
      await b.pagar();
      expect(
        [for (final d in b.desafios) d.ligadura['monto']],
        ['12.00', '12.50'],
      );
      expect(
        b.desafios[1].ligadura['claveIdempotencia'],
        isNot(b.desafios[0].ligadura['claveIdempotencia']),
      );
      expect(b.pagos.single.clave, b.desafios[1].ligadura['claveIdempotencia']);
    },
  );

  testWidgets('inválido: código incorrecto → no se paga y se pide otro', (
    t,
  ) async {
    final b = _Banco(t);
    await b.montar(rechazosDelCodigo: ['AP-CU04-04']);
    await b.pagar();
    expect(b.pagos, isEmpty);
    expect(find.text('Ese código no es el correcto'), findsOneWidget);
    expect(find.textContaining('texto crudo'), findsNothing);
    await t.tap(find.text('Pedir otro código'));
    await asentar(t);
    expect(b.desafios, hasLength(2));
    expect(b.desafios[1].clave, isNot(b.desafios[0].clave));
  });

  testWidgets(
    'inválido: el servidor no acepta la evidencia → no se pagó, y se puede pedir otro código',
    (t) async {
      final b = _Banco(t);
      await b.montar(respuesta: (422, _error('AP-CU12-16')));
      await b.pagar();
      expect(find.text('El pago no se hizo'), findsOneWidget);
      expect(find.textContaining('El código ya no vale'), findsOneWidget);
      expect(find.text('Pagar Bs 45,00'), findsOneWidget);
    },
  );

  for (final (estado, codigo) in [
    (401, 'AP-SES-01'),
    (403, 'AP-SEG-01'),
    (429, 'AP-LIM-01'),
    (409, 'AP-CU00-02'),
    (422, 'AP-CU12-12'),
    (422, 'AP-XX99-99'),
  ]) {
    testWidgets(
      'inválido: en duda, un $estado $codigo al comprobar no la resuelve: sigue en duda, misma clave',
      (t) async {
        final b = _Banco(t)..cortes = 1;
        await b.montar(
          leido: _leido(monto: null),
          respuesta: (201, _pagado(monto: '12.50')),
        );
        await teclearMonto(t, '12,50');
        await t.pump();
        await b.pagar();
        b.antes.add((estado, codigo));
        await t.tap(find.text('Comprobar el pago'));
        await asentar(t);
        expect(find.text('El pago no se hizo'), findsNothing);
        expect(find.text('No sabemos si el pago salió'), findsOneWidget);
        await t.tap(find.text('Comprobar el pago'));
        await asentar(t);
        expect(b.pagos, hasLength(3));
        expect({for (final p in b.pagos) p.clave}, hasLength(1));
        expect(b.desafios, hasLength(1));
        expect(find.text('Pago hecho'), findsOneWidget);
      },
    );
  }

  testWidgets(
    'límite: una sesión vencida en el PRIMER intento no es una duda: no se pagó',
    (t) async {
      final b = _Banco(t)..antes.add((401, 'AP-SES-01'));
      await b.montar();
      await b.pagar();
      expect(find.text('El pago no se hizo'), findsOneWidget);
      expect(find.text('No sabemos si el pago salió'), findsNothing);
    },
  );

  testWidgets('inválido: «sigue en proceso» en el primer intento es una duda', (
    t,
  ) async {
    final b = _Banco(t)..antes.add((409, 'AP-CU00-02'));
    await b.montar();
    await b.pagar();
    expect(find.text('No sabemos si el pago salió'), findsOneWidget);
    expect(find.text('El pago no se hizo'), findsNothing);
  });
}
