import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// Pagar la cuota pide el código (aportes 5.1.0). El servidor es un DOBLE declarado: comprueba la
/// ligadura como el real, cobra una vez por clave y devuelve el original al repetir. Datos
/// SINTÉTICOS.
const _cuota = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _ruta = '/aportes/obligaciones/$_cuota/pago-con-saldo';

typedef _Pago = ({String clave, Map<String, dynamic> cuerpo});

void main() {
  late List<_Pago> pagos;
  late Set<String> cobradas;
  late List<Map<String, dynamic>> desafios;
  late String pendiente;

  /// Qué hace el servidor con el próximo pago: `null` cobra bien.
  late String? rechazo;
  late bool pierdeLaRespuesta;
  late bool sinBilletera;

  setUp(() {
    pagos = [];
    cobradas = {};
    desafios = [];
    pendiente = '500.00';
    rechazo = null;
    pierdeLaRespuesta = false;
    sinBilletera = false;
  });

  void servidor(RequestOptions o, RequestInterceptorHandler h) {
    Map<String, dynamic> cuerpo() => Map<String, dynamic>.from(
      (o.data is String ? jsonDecode(o.data as String) : o.data) as Map,
    );
    void ok(Object d, [int e = 200]) =>
        h.resolve(Response(requestOptions: o, statusCode: e, data: d));
    void no(String codigo) => h.reject(
      DioException.badResponse(
        statusCode: 422,
        requestOptions: o,
        response: Response(
          requestOptions: o,
          statusCode: 422,
          data: {'codigo': codigo, 'mensaje': 'crudo', 'trazaId': 't'},
        ),
      ),
      true,
    );
    Map<String, dynamic> bs(String m) => {'monto': m, 'moneda': 'BOB'};
    switch (o.path) {
      case '/aportes/obligaciones/$_cuota':
        ok({
          'obligacionId': _cuota,
          'grupoId': '00000000-0000-4000-8000-0000000000f1',
          'periodoId': '00000000-0000-4000-8000-0000000000e1',
          'tipo': 'APORTE_PERIODICO',
          'pendiente': bs(pendiente),
          'estado': 'PENDIENTE',
          'vence': '2026-12-05',
        });
      case '/billetera/cuentas/propia' when sinBilletera:
        no('AP-CU13-01');
      case '/billetera/cuentas/propia':
        ok({'cuentaId': _cuenta, 'moneda': 'BOB', 'estado': 'ACTIVA'});
      case '/billetera/$_cuenta/saldo':
        ok({
          'cuentaId': _cuenta,
          'disponible': bs('900.00'),
          'retenido': bs('0.00'),
          'alCorteDe': '2026-12-26T12:00:00Z',
        });
      case '/sesiones/desafios':
        desafios.add(cuerpo());
        h.next(o);
      case _ruta:
        final clave = o.headers['Idempotency-Key'] as String;
        pagos.add((clave: clave, cuerpo: cuerpo()));
        if (rechazo != null) return no(rechazo!);
        final esNuevo = cobradas.add(clave);
        if (pierdeLaRespuesta) {
          pierdeLaRespuesta = false;
          return h.reject(
            DioException.connectionError(requestOptions: o, reason: 'corte'),
            true,
          );
        }
        final original =
            ejemplo('aportes', 'pagarCuotaConSaldo', 'ok')['cuerpo']
                as Map<String, dynamic>;
        ok({...original, 'esNuevo': esNuevo}, esNuevo ? 201 : 200);
      default:
        h.next(o);
    }
  }

  Future<void> abrir(WidgetTester t) async {
    t.view.physicalSize = const Size(412, 1600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    conSegundoFactor(adaptador);
    dio.interceptors.insert(0, InterceptorsWrapper(onRequest: servidor));
    await t.pumpWidget(
      conApp(
        const PantallaAportar(obligacionId: _cuota),
        dio: dio,
        movimientoReducido: true,
        pagosDePrueba: false,
      ),
    );
    await asentar(t);
  }

  Finder boton(String texto) => find.widgetWithText(Boton, texto);

  Future<void> aportar(WidgetTester t) async {
    await t.tap(boton('Aportar Bs 500,00'));
    await asentar(t);
  }

  final hecho = find.text('Tu aporte quedó registrado');

  testWidgets(
    'pide el código mostrando el importe, ligado a esta cuota, y recién ahí paga',
    (t) async {
      await abrir(t);
      await aportar(t);
      expect(find.text('Confirmá el pago de tu cuota'), findsOneWidget);
      expect(find.text('Para tu cuota'), findsOneWidget);
      expect(pagos, isEmpty);

      await escribirCodigo(t);
      expect(hecho, findsOneWidget);
      expect(desafios.single['proposito'], 'PAGO_CUOTA');
      expect(desafios.single['ligadura'], {
        'cuentaBilleteraId': _cuenta,
        'instrumentoDestinoId': _cuota,
        'monto': '500.00',
        'moneda': 'BOB',
        'claveIdempotencia': pagos.single.clave,
      });
      expect(pagos.single.cuerpo.keys, ['cuentaBilleteraId', 'evidenciaMfa']);
    },
  );

  testWidgets('volver sin pagar no manda nada y deja pagar después', (t) async {
    await abrir(t);
    await aportar(t);
    await t.tap(find.text('Volver sin pagar'));
    await asentar(t);
    expect(pagos, isEmpty);
    await aportar(t);
    await escribirCodigo(t);
    expect(hecho, findsOneWidget);
    expect(cobradas, hasLength(1));
  });

  testWidgets(
    'se pierde la respuesta: comprobar es el mismo pago, sin otro código y sin cobrar dos veces',
    (t) async {
      pierdeLaRespuesta = true;
      await abrir(t);
      await aportar(t);
      await escribirCodigo(t);
      expect(find.text('No sabemos si tu pago salió'), findsOneWidget);
      expect(hecho, findsNothing);

      await t.tap(boton('Comprobar el pago'));
      await asentar(t);
      expect(hecho, findsOneWidget);
      expect(pagos, hasLength(2));
      expect(pagos.first.clave, pagos.last.clave);
      expect(pagos.first.cuerpo, pagos.last.cuerpo);
      expect(desafios, hasLength(1));
      expect(cobradas, hasLength(1));
    },
  );

  testWidgets('dos toques seguidos abren un solo código y pagan una vez', (
    t,
  ) async {
    await abrir(t);
    final pagar = t.widget<Boton>(boton('Aportar Bs 500,00')).onPressed!;
    pagar();
    pagar();
    await asentar(t);
    await escribirCodigo(t);
    expect(desafios, hasLength(1));
    expect(pagos, hasLength(1));
  });

  testWidgets(
    'cambió lo que se debe (AP-CU21-14): lo explica, relee el importe y pide otro código con otra clave',
    (t) async {
      rechazo = 'AP-CU21-14';
      await abrir(t);
      await aportar(t);
      pendiente = '510.00';
      await escribirCodigo(t);
      expect(find.textContaining('cambió lo que debés'), findsOneWidget);
      expect(find.textContaining('crudo'), findsNothing);
      expect(cobradas, isEmpty);

      rechazo = null;
      await t.tap(boton('Aportar Bs 510,00'));
      await asentar(t);
      await escribirCodigo(t);
      expect(hecho, findsOneWidget);
      expect((desafios.last['ligadura'] as Map)['monto'], '510.00');
      expect(pagos.first.clave, isNot(pagos.last.clave));
    },
  );

  for (final (codigo, texto) in [
    ('AP-CU21-03', 'No te alcanza el saldo'),
    ('AP-CU21-13', 'Falta confirmar este pago'),
    ('AP-CU21-15', 'No pudimos comprobar tu saldo'),
    ('AP-CU21-17', 'entraste a este grupo después'),
    ('AP-CU21-18', 'ya tiene un pago en proceso'),
    ('AP-CU21-19', 'no alcanza para los dos'),
  ]) {
    testWidgets('$codigo dice el motivo y no deja en duda', (t) async {
      rechazo = codigo;
      await abrir(t);
      await aportar(t);
      await escribirCodigo(t);
      expect(find.textContaining(texto), findsOneWidget);
      expect(find.text('No sabemos si tu pago salió'), findsNothing);
      expect(hecho, findsNothing);
    });
  }

  testWidgets('sin billetera activa no se pide un código que no sirve', (
    t,
  ) async {
    sinBilletera = true;
    await abrir(t);
    expect(t.widget<Boton>(boton('Aportar Bs 500,00')).onPressed, isNull);
  });
}
