import 'package:aportaya_diseno/atomos/codigo_q_r.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/textos_de_la_cuota_por_qr.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_cuota_por_qr.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _obligacion = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _ruta = '/aportes/obligaciones/$_obligacion/orden-de-cobro';

/// CU-21 · la cuota por QR externo. El servidor está doblado (DOBLE declarado, regla 65).
void main() {
  Map<String, dynamic> orden(String estado, {int minutos = 10, String? qr}) => {
    ...Map<String, dynamic>.from(
      ejemplo('aportes', 'emitirOrdenDeCobroDeCuota', 'ok')['cuerpo'] as Map,
    ),
    'estado': estado,
    'contenidoQr': qr,
    'expiraEn': DateTime.now()
        .add(Duration(minutes: minutos))
        .toUtc()
        .toIso8601String(),
  };

  Map<String, dynamic> saldada() => {
    ...Map<String, dynamic>.from(
      ejemplo('aportes', 'consultarMiObligacion', 'ok')['cuerpo'] as Map,
    ),
    'estado': 'PAGADO',
    'pendiente': {'monto': '0.00', 'moneda': 'BOB'},
  };

  Map<String, dynamic> rechazo(String codigo) => {
    'codigo': codigo,
    'mensaje': 'x',
    'trazaId': 'traza-de-prueba',
  };

  Future<void> montar(
    WidgetTester tester,
    Widget hijo,
    Dio dio, {
    List? extra,
  }) {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    return tester.pumpWidget(conApp(hijo, dio: dio, extra: [...?extra]));
  }

  /// Sin `pumpAndSettle`: la cuenta regresiva tiene un reloj vivo.
  Future<void> esperar(WidgetTester tester) async {
    for (var i = 0; i < 4; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  Future<List<String>> abrir(
    WidgetTester tester,
    List<(int, Map<String, dynamic>)> respuestas,
  ) async {
    final (:dio, adaptador: _) = dioSimulado();
    final claves = <String>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          // Tras PAGADA la pantalla relee la cuota: acá, saldada.
          if (o.path == '/aportes/obligaciones/$_obligacion') {
            return h.resolve(
              Response(requestOptions: o, statusCode: 200, data: saldada()),
            );
          }
          if (o.path != _ruta) return h.next(o);
          claves.add(o.headers['Idempotency-Key'] as String);
          final (estado, cuerpo) =
              respuestas[(claves.length - 1).clamp(0, respuestas.length - 1)];
          final r = Response(
            requestOptions: o,
            statusCode: estado,
            data: cuerpo,
          );
          if (estado < 300) return h.resolve(r);
          h.reject(
            DioException.badResponse(
              statusCode: estado,
              requestOptions: o,
              response: r,
            ),
            true,
          );
        },
      ),
    );
    await montar(
      tester,
      const PantallaCuotaPorQr(obligacionId: _obligacion),
      dio,
    );
    return claves;
  }

  testWidgets('cargando: se anuncia mientras no hay orden', (tester) async {
    await abrir(tester, [(201, orden('GENERADA', qr: 'qr-1'))]);
    expect(find.byType(Esqueleto), findsOneWidget);
    await esperar(tester);
  });

  testWidgets(
    'con datos: monto del servidor y QR; volver a mirar usa la misma clave y dice pagada',
    (tester) async {
      final claves = await abrir(tester, [
        (201, orden('GENERADA', qr: 'qr-1')),
        (200, orden('PAGADA')),
      ]);
      await esperar(tester);
      expect(find.byType(CodigoQR), findsOneWidget);
      expect(find.textContaining('4,44'), findsWidgets);

      await tester.tap(find.text(TextosDeLaCuotaPorQr.yaPague));
      await esperar(tester);

      expect(claves, hasLength(2));
      expect(claves.toSet(), hasLength(1));
      expect(find.text(TextosDeLaCuotaPorQr.pagada), findsOneWidget);
      expect(find.byType(CodigoQR), findsNothing);
    },
  );

  testWidgets('vencido: sin QR, y pedir otro va con una clave nueva', (
    tester,
  ) async {
    final claves = await abrir(tester, [
      (200, orden('EXPIRADA')),
      (201, orden('GENERADA', qr: 'qr-2')),
    ]);
    await esperar(tester);
    expect(find.text(TextosDeLaCuotaPorQr.vencido), findsOneWidget);
    expect(find.byType(CodigoQR), findsNothing);

    await tester.tap(find.text(TextosDeLaCuotaPorQr.pedirOtro));
    await esperar(tester);

    expect(claves.toSet(), hasLength(2));
    expect(find.byType(CodigoQR), findsOneWidget);
  });

  testWidgets('vencido en pantalla: la cuenta llega a cero y el QR se oculta', (
    tester,
  ) async {
    await abrir(tester, [(201, orden('GENERADA', minutos: -1, qr: 'qr-1'))]);
    await esperar(tester);
    expect(find.text(TextosDeLaCuotaPorQr.vencido), findsOneWidget);
    expect(find.byType(CodigoQR), findsNothing);
  });

  testWidgets('anulada: avisa que no se pague', (tester) async {
    await abrir(tester, [(200, orden('ANULADA'))]);
    await esperar(tester);
    expect(find.text(TextosDeLaCuotaPorQr.anulado), findsOneWidget);
    expect(find.byType(CodigoQR), findsNothing);
  });

  testWidgets('vacío: nada por pagar', (tester) async {
    await abrir(tester, [(422, rechazo('AP-CU21-01'))]);
    await esperar(tester);
    expect(find.text(TextosDeLaCuotaPorQr.sinDeuda), findsOneWidget);
  });

  testWidgets('apagado: lo dice y no ofrece reintentar', (tester) async {
    await abrir(tester, [(422, rechazo('AP-CU21-21'))]);
    await esperar(tester);
    expect(find.text(TextosDeLaCuotaPorQr.apagado), findsOneWidget);
    expect(find.text('Volver a intentar'), findsNothing);
  });

  testWidgets('error: se puede reintentar y llega el QR', (tester) async {
    await abrir(tester, [
      (503, {'mensaje': 'caído'}),
      (201, orden('GENERADA', qr: 'qr-1')),
    ]);
    await esperar(tester);
    await tester.tap(find.text('Volver a intentar'));
    await esperar(tester);
    expect(find.byType(CodigoQR), findsOneWidget);
  });
}
