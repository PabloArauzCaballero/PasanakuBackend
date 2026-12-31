import 'package:aportaya_diseno/atomos/codigo_q_r.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligacion_abierta.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/obligaciones_por_api.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/dominio/proveedores_de_obligaciones.dart';
import 'package:aportaya_movil/pantallas/pasanaku/aporte/textos_de_la_cuota_por_qr.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_cuota_por_qr.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _obligacion = '68a98585-2854-4b71-80fd-5ef490fe60f6';
const _ruta = '/aportes/obligaciones/$_obligacion/orden-de-cobro';

/// CU-21 · se pagó un QR viejo y la cuota todavía debe (un recargo posterior). El servidor
/// está doblado (DOBLE declarado, regla 65).
void main() {
  Map<String, dynamic> orden(String estado, {String? qr}) => {
    ...Map<String, dynamic>.from(
      ejemplo('aportes', 'emitirOrdenDeCobroDeCuota', 'ok')['cuerpo'] as Map,
    ),
    'estado': estado,
    'contenidoQr': qr,
    'expiraEn': DateTime.now()
        .add(const Duration(minutes: 10))
        .toUtc()
        .toIso8601String(),
  };

  /// Sin `pumpAndSettle`: la cuenta regresiva tiene un reloj vivo.
  Future<void> esperar(WidgetTester tester) async {
    for (var i = 0; i < 4; i++) {
      await tester.pump(const Duration(milliseconds: 100));
    }
  }

  /// Un DOBLE de la pasarela y de la cuota; devuelve las claves usadas y cómo volver a entrar.
  Future<(List<String>, Future<void> Function())> abrir(
    WidgetTester tester, {
    required String pendiente,
    required String estado,
    required List<Map<String, dynamic>> ordenes,
  }) async {
    tester.view.physicalSize = const Size(1080, 2280);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    final (:dio, adaptador: _) = dioSimulado();
    final claves = <String>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path != _ruta) return h.next(o);
          claves.add(o.headers['Idempotency-Key'] as String);
          h.resolve(
            Response(
              requestOptions: o,
              statusCode: 200,
              data: ordenes[(claves.length - 1).clamp(0, ordenes.length - 1)],
            ),
          );
        },
      ),
    );
    Widget app(Widget hijo) => conApp(
      hijo,
      dio: dio,
      extra: [
        puertoDeObligacionesProvider.overrideWithValue(
          _Cuota(pendiente, estado),
        ),
      ],
    );
    const pantalla = PantallaCuotaPorQr(obligacionId: _obligacion);
    await tester.pumpWidget(app(pantalla));
    await esperar(tester);
    Future<void> volverAEntrar() async {
      await tester.pumpWidget(app(const SizedBox.shrink()));
      await esperar(tester);
      await tester.pumpWidget(app(pantalla));
      await esperar(tester);
    }

    return (claves, volverAEntrar);
  }

  testWidgets('pagada pero con saldo: dice cuánto falta y deja pedirlo', (
    tester,
  ) async {
    final (claves, _) = await abrir(
      tester,
      pendiente: '5.00',
      estado: 'PAGADO_PARCIAL',
      ordenes: [
        orden('PAGADA'),
        orden('GENERADA', qr: 'qr-5'),
      ],
    );
    expect(find.textContaining('5,00'), findsOneWidget);
    expect(find.text(TextosDeLaCuotaPorQr.pagada), findsNothing);

    await tester.tap(find.text(TextosDeLaCuotaPorQr.pedirOtro));
    await esperar(tester);

    expect(claves.toSet(), hasLength(2));
    expect(find.byType(CodigoQR), findsOneWidget);
  });

  testWidgets('la clave se libera al llegar PAGADA: al volver se pide otra', (
    tester,
  ) async {
    final (claves, volverAEntrar) = await abrir(
      tester,
      pendiente: '5.00',
      estado: 'PAGADO_PARCIAL',
      ordenes: [
        orden('PAGADA'),
        orden('GENERADA', qr: 'qr-5'),
      ],
    );
    await volverAEntrar();

    expect(claves, hasLength(2));
    expect(claves.toSet(), hasLength(2));
    expect(find.byType(CodigoQR), findsOneWidget);
  });

  testWidgets('pagada del todo: lo dice y no ofrece otro QR', (tester) async {
    await abrir(
      tester,
      pendiente: '0.00',
      estado: 'PAGADO',
      ordenes: [orden('PAGADA')],
    );
    expect(find.text(TextosDeLaCuotaPorQr.pagada), findsOneWidget);
    expect(find.text(TextosDeLaCuotaPorQr.pedirOtro), findsNothing);
  });
}

class _Cuota implements PuertoDeObligaciones {
  _Cuota(this.pendiente, this.estado);
  final String pendiente;
  final String estado;

  @override
  Future<ObligacionAbierta> obligacion(String obligacionId) async =>
      obligacionDesdeJson({
        ...Map<String, dynamic>.from(
          ejemplo('aportes', 'consultarMiObligacion', 'ok')['cuerpo'] as Map,
        ),
        'pendiente': {'monto': pendiente, 'moneda': 'BOB'},
        'estado': estado,
        'pagoEnProceso': false,
        'cuotaPorQrDisponible': true,
      });

  @override
  Future<List<ObligacionAbierta>> abiertas(String participanteId) async => [];
}
