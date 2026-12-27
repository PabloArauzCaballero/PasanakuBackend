import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_qr_de_recarga.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// Condición 245: una recarga sin QR muestra cómo terminó, sin salir y volver a entrar. El
/// servidor es un DOBLE declarado: la orden cambia de estado y la app se entera preguntando.
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _orden = 'fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2';

void main() {
  late String estado;
  late bool sinRed;
  late DateTime vence;
  var consultas = 0;

  setUp(() {
    estado = 'PENDIENTE';
    sinRed = false;
    consultas = 0;
    vence = DateTime.now().add(const Duration(minutes: 10));
  });

  Map<String, dynamic> orden() => {
    'ordenRecargaId': _orden,
    'estado': estado,
    'expiraEn': vence.toUtc().toIso8601String(),
    'acreditara': {'monto': '100.00', 'moneda': 'BOB'},
  };

  Future<void> montar(WidgetTester t, Widget pantalla) async {
    t.view.physicalSize = const Size(412, 1400);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    adaptador
      ..onPost(
        '/billetera/cotizaciones',
        (s) => s.reply(200, {
          'base': {'monto': '100.00', 'moneda': 'BOB'},
          'comision': {'monto': '0.00', 'moneda': 'BOB'},
          'impuesto': {'monto': '0.00', 'moneda': 'BOB'},
          'costoTotal': {'monto': '0.00', 'moneda': 'BOB'},
          'neto': {'monto': '100.00', 'moneda': 'BOB'},
          'gratuita': true,
        }),
      )
      ..onPost('/billetera/recargas', (s) => s.reply(201, orden()))
      ..onGet(
        '/billetera/$_cuenta/saldo',
        (s) => s.reply(
          200,
          ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
        ),
      );
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path != '/billetera/recargas/$_orden') return h.next(o);
          consultas++;
          if (sinRed) {
            return h.reject(
              DioException.connectionError(requestOptions: o, reason: 'corte'),
              true,
            );
          }
          h.resolve(
            Response(requestOptions: o, statusCode: 200, data: orden()),
          );
        },
      ),
    );
    await t.pumpWidget(
      conApp(
        pantalla,
        dio: dio,
        pagosDePrueba: false,
        movimientoReducido: true,
        extra: [
          esperasDeSeguimientoProvider.overrideWithValue(const [
            Duration(seconds: 2),
          ]),
        ],
      ),
    );
    await asentar(t);
  }

  Future<void> pedirla(WidgetTester t) async {
    await montar(t, const PantallaRecargar(cuentaId: _cuenta));
    await teclearMonto(t, '100');
    await t.tap(find.text('Ver cuánto se acredita'));
    await asentar(t);
    await t.tap(find.text('Generar QR'));
    await asentar(t);
    expect(find.text('Tu recarga quedó en camino.'), findsOneWidget);
  }

  Future<void> seguir(WidgetTester t) async {
    await t.pump(const Duration(seconds: 3));
    await asentar(t);
  }

  for (final (como, titulo) in [
    ('ACREDITADA', 'Tu recarga se acreditó.'),
    ('RECHAZADA', 'No pudimos acreditar esta recarga.'),
    ('EXPIRADA', 'Esta recarga venció.'),
    ('REVERSADA', 'Esta recarga se devolvió.'),
  ]) {
    testWidgets('$como: lo dice en la misma pantalla', (t) async {
      await pedirla(t);
      expect(find.textContaining('QR vence'), findsNothing);
      estado = como;
      await seguir(t);
      expect(find.text(titulo), findsOneWidget);
      expect(find.text('Tu recarga quedó en camino.'), findsNothing);
      expect(
        find.text('Recargar mi billetera'),
        como == 'ACREDITADA' ? findsNothing : findsOneWidget,
      );
      // Terminada, no se pregunta más.
      final hasta = consultas;
      await seguir(t);
      expect(consultas, hasta);
    });
  }

  testWidgets('mientras el banco no contesta sigue en camino', (t) async {
    await pedirla(t);
    await seguir(t);
    expect(find.text('Tu recarga quedó en camino.'), findsOneWidget);
    expect(find.text('Tu recarga se acreditó.'), findsNothing);
    expect(consultas, greaterThan(1));
  });

  testWidgets('sin poder preguntar lo dice, y reintentar muestra el final', (
    t,
  ) async {
    sinRed = true;
    await pedirla(t);
    expect(find.text('Volver a intentar'), findsOneWidget);
    sinRed = false;
    estado = 'ACREDITADA';
    await t.ensureVisible(find.text('Volver a intentar'));
    await t.tap(find.text('Volver a intentar'));
    await asentar(t);
    expect(find.text('Tu recarga se acreditó.'), findsOneWidget);
  });

  testWidgets('se le acaba el plazo: vencida', (t) async {
    vence = DateTime.now().subtract(const Duration(minutes: 1));
    await montar(
      t,
      const PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden),
    );
    expect(find.text('Esta recarga venció.'), findsOneWidget);
  });

  testWidgets('volver a una orden sin QR no se rompe y la sigue', (t) async {
    await montar(
      t,
      const PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden),
    );
    expect(t.takeException(), isNull);
    expect(find.text('Tu recarga quedó en camino.'), findsOneWidget);
    estado = 'ACREDITADA';
    await seguir(t);
    expect(find.text('Tu recarga se acreditó.'), findsOneWidget);
  });
}
