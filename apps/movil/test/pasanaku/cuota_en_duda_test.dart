import 'dart:convert';

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart'
    show ahoraProvider;
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_aportar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Pagar la cuota y quedarse sin respuesta. El servidor es un DOBLE declarado: cobra una vez por clave, devuelve el original al
/// repetir y, cuando le preguntan por una clave, la cierra si no la tiene (aportes 4.16.0). Datos SINTÉTICOS.
const _cuota = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _ruta = '/aportes/obligaciones/$_cuota/pago-con-saldo';
const _cierre = '$_ruta/claves/cierre';

void main() {
  late List<String> pagos;
  late List<String> preguntas;
  late Set<String> cobradas;
  late Set<String> cerradas;
  late DateTime ahora;

  /// Qué pasa con cada pago, en orden: `null` contesta bien.
  late List<String?> fallos;
  late String estadoPago;
  late bool procesando;

  setUp(() {
    pagos = [];
    preguntas = [];
    cobradas = {};
    cerradas = {};
    ahora = DateTime.utc(2026, 12, 27, 12);
    fallos = [];
    estadoPago = 'ACREDITADO';
    procesando = false;
  });

  void servidor(RequestOptions o, RequestInterceptorHandler h) {
    void ok(Object d, [int e = 200]) =>
        h.resolve(Response(requestOptions: o, statusCode: e, data: d));
    void no(int estado, String codigo) => h.reject(
      DioException.badResponse(
        statusCode: estado,
        requestOptions: o,
        response: Response(
          requestOptions: o,
          statusCode: estado,
          data: {'codigo': codigo, 'mensaje': 'crudo', 'trazaId': 't'},
        ),
      ),
      true,
    );
    void corte() => h.reject(
      DioException.connectionError(requestOptions: o, reason: 'corte'),
      true,
    );
    Map<String, dynamic> bs(String m) => {'monto': m, 'moneda': 'BOB'};
    final clave = '${o.headers['Idempotency-Key']}';
    switch (o.path) {
      case '/aportes/obligaciones/$_cuota':
        ok({
          'obligacionId': _cuota,
          'grupoId': '00000000-0000-4000-8000-0000000000f1',
          'periodoId': '00000000-0000-4000-8000-0000000000e1',
          'tipo': 'APORTE_PERIODICO',
          'pendiente': bs('500.00'),
          'estado': 'PENDIENTE',
          'vence': '2027-01-05',
        });
      case '/billetera/cuentas/propia':
        ok({'cuentaId': _cuenta, 'moneda': 'BOB', 'estado': 'ACTIVA'});
      case '/billetera/$_cuenta/saldo':
        ok({
          'cuentaId': _cuenta,
          'disponible': bs('900.00'),
          'retenido': bs('0.00'),
          'alCorteDe': '2026-12-26T12:00:00Z',
        });
      case _ruta:
        // Este acto no lleva código: el cuerpo sigue sin campos.
        expect(
          jsonDecode('${o.data is String ? o.data : jsonEncode(o.data)}'),
          isEmpty,
        );
        pagos.add(clave);
        final fallo = fallos.isEmpty ? null : fallos.removeAt(0);
        if (cerradas.contains(clave)) return no(409, 'AP-CU00-06');
        if (fallo == 'no llega') return corte();
        if (fallo != null && fallo != 'se pierde') return no(422, fallo);
        final esNuevo = cobradas.add(clave);
        if (fallo == 'se pierde') return corte();
        final original =
            ejemplo('aportes', 'pagarCuotaConSaldo', 'ok')['cuerpo']
                as Map<String, dynamic>;
        ok({...original, 'esNuevo': esNuevo}, esNuevo ? 201 : 200);
      case _cierre:
        preguntas.add(clave);
        if (procesando) return no(409, 'AP-CU00-02');
        if (cobradas.contains(clave)) {
          return ok({
            'resultado': 'HECHA',
            'pagoId': _cuenta,
            'estadoPago': estadoPago,
            'monto': bs('500.00'),
          });
        }
        cerradas.add(clave);
        ok({'resultado': 'CERRADA'});
      default:
        h.next(o);
    }
  }

  Finder boton(String texto) => find.widgetWithText(Boton, texto);
  final enDuda = find.text('No sabemos si tu pago salió');
  final hecho = find.text('Tu aporte quedó registrado');

  Future<void> tocar(WidgetTester t, String texto) async {
    await t.tap(boton(texto));
    await asentar(t);
  }

  /// Abre la cuota y manda el pago, que se queda sin respuesta.
  Future<void> pagarSinRespuesta(WidgetTester t, String fallo) async {
    fallos = [fallo];
    t.view.physicalSize = const Size(412, 1600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, adaptador: _) = dioSimulado();
    dio.interceptors.insert(0, InterceptorsWrapper(onRequest: servidor));
    await t.pumpWidget(
      conApp(
        const PantallaAportar(obligacionId: _cuota),
        dio: dio,
        movimientoReducido: true,
        pagosDePrueba: false,
        extra: [ahoraProvider.overrideWithValue(() => ahora)],
      ),
    );
    await asentar(t);
    await tocar(t, 'Aportar Bs 500,00');
    expect(enDuda, findsOneWidget);
    expect(hecho, findsNothing);
    expect(boton('Aportar Bs 500,00'), findsNothing);
  }

  for (final fallo in ['se pierde', 'no llega']) {
    testWidgets(
      'enseguida, comprobar es el mismo pago ($fallo): la misma clave y un solo cobro',
      (t) async {
        await pagarSinRespuesta(t, fallo);
        await tocar(t, 'Comprobar el pago');
        expect(hecho, findsOneWidget);
        expect(pagos, hasLength(2));
        expect(pagos.toSet(), hasLength(1));
        expect(cobradas, hasLength(1));
        expect(preguntas, isEmpty);
      },
    );
  }

  testWidgets(
    'pasado un minuto pregunta por esa clave: si salió, muestra el aporte sin cobrar otra vez',
    (t) async {
      await pagarSinRespuesta(t, 'se pierde');
      ahora = ahora.add(const Duration(seconds: 61));
      await tocar(t, 'Comprobar el pago');
      expect(preguntas, [pagos.first]);
      expect(hecho, findsOneWidget);
      expect(cobradas, hasLength(1));
    },
  );

  testWidgets(
    'pasado un minuto y sin haber salido: lo dice, y pagar de nuevo es otro pago',
    (t) async {
      await pagarSinRespuesta(t, 'no llega');
      ahora = ahora.add(const Duration(seconds: 61));
      await tocar(t, 'Comprobar el pago');
      expect(find.text('Tu pago no salió'), findsOneWidget);
      expect(pagos, hasLength(1));
      expect(cobradas, isEmpty);

      await tocar(t, 'Aportar Bs 500,00');
      expect(hecho, findsOneWidget);
      expect(pagos.last, isNot(pagos.first));
    },
  );

  testWidgets('un pago registrado que se rechazó tampoco salió', (t) async {
    await pagarSinRespuesta(t, 'se pierde');
    estadoPago = 'RECHAZADO';
    ahora = ahora.add(const Duration(seconds: 61));
    await tocar(t, 'Comprobar el pago');
    expect(find.text('Tu pago no salió'), findsOneWidget);
    expect(pagos, hasLength(1));
  });

  testWidgets(
    'si la pregunta no se puede contestar sigue en duda, con la misma clave',
    (t) async {
      await pagarSinRespuesta(t, 'se pierde');
      procesando = true;
      ahora = ahora.add(const Duration(seconds: 61));
      await tocar(t, 'Comprobar el pago');
      expect(enDuda, findsOneWidget);
      procesando = false;
      await tocar(t, 'Comprobar el pago');
      expect(hecho, findsOneWidget);
      expect(preguntas.toSet(), {pagos.first});
      expect(cobradas, hasLength(1));
    },
  );

  testWidgets('en duda, un «no pude verificarlo» no la resuelve', (t) async {
    await pagarSinRespuesta(t, 'se pierde');
    fallos = ['AP-CU21-07'];
    await tocar(t, 'Comprobar el pago');
    expect(enDuda, findsOneWidget);
  });
}
