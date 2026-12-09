import 'dart:convert';

import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';
const idCotizacion = '2d99bf01-8ba8-4b71-859c-e0b90b9420a7';

/// H5.S1.M5 · cotizar antes de solicitar, con la misma clave de idempotencia. Tres niveles del
/// contrato `cotizarOperacion` → `solicitarRecarga` (regla 65 no aplica: el contrato es real,
/// el doble es solo el transporte).
void main() {
  Future<({List<Map<String, dynamic>> solicitudes, List<String> pasos})>
  recorrer(
    WidgetTester tester, {
    required Map<String, dynamic> cotizacion,
    int estadoDeCotizacion = 200,
  }) async {
    final (:dio, :adaptador) = dioSimulado();
    final solicitudes = <Map<String, dynamic>>[];
    final pasos = <String>[];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.method == 'POST') pasos.add(o.path);
          if (o.path == '/billetera/recargas') {
            solicitudes.add(
              Map<String, dynamic>.from(
                o.data is String
                    ? jsonDecode(o.data as String) as Map
                    : o.data as Map,
              ),
            );
          }
          h.next(o);
        },
      ),
    );
    adaptador.onPost(
      '/billetera/cotizaciones',
      (s) => s.reply(estadoDeCotizacion, cotizacion),
    );
    adaptador.onPost(
      '/billetera/recargas',
      (s) => s.reply(
        201,
        ejemplo(
          'nucleo-financiero',
          'solicitarRecarga',
          'qrDePrueba',
        )['cuerpo'],
      ),
    );
    adaptador.onGet(
      '/billetera/$cuenta/saldo',
      (s) => s.reply(
        200,
        ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
      ),
    );
    await tester.pumpWidget(
      conApp(const PantallaRecargar(cuentaId: cuenta), dio: dio),
    );
    await tester.pump();
    await tester.enterText(find.byType(TextField).first, '250,00');
    await tester.pump();
    await tester.tap(
      find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
    );
    await asentar(tester);
    if (estadoDeCotizacion == 200) {
      await tester.tap(find.widgetWithText(FilledButton, 'Recargar'));
      await asentar(tester);
    }
    return (solicitudes: solicitudes, pasos: pasos);
  }

  Map<String, dynamic> cuerpoDeCotizacion({required bool gratuita}) => {
    ...Map<String, dynamic>.from(
      ejemplo('nucleo-financiero', 'cotizarOperacion', 'ok')['cuerpo'] as Map,
    ),
    'cotizacionId': idCotizacion,
    'gratuita': gratuita,
  };

  testWidgets(
    'correcto: con costo, la solicitud cita el cotizacionId y va después de cotizar',
    (tester) async {
      final r = await recorrer(
        tester,
        cotizacion: cuerpoDeCotizacion(gratuita: false),
      );
      expect(r.pasos, ['/billetera/cotizaciones', '/billetera/recargas']);
      expect(r.solicitudes.single['cotizacionId'], idCotizacion);
      expect(r.solicitudes.single['medio'], 'QR');
    },
  );

  testWidgets(
    'límite: operación gratuita, la solicitud sale sin cotizacionId',
    (tester) async {
      final r = await recorrer(
        tester,
        cotizacion: cuerpoDeCotizacion(gratuita: true),
      );
      expect(r.solicitudes.single.containsKey('cotizacionId'), isFalse);
      expect(
        find.text('Esta recarga no tiene costo.'),
        findsNothing,
        reason: 'tras confirmar ya se muestra el QR, no el desglose',
      );
    },
  );

  testWidgets(
    'inválido: si la cotización falla (422), no se crea ninguna orden y se explica',
    (tester) async {
      final r = await recorrer(
        tester,
        cotizacion: {
          'codigo': 'AP-CU10-01',
          'mensaje': 'Límite excedido',
          'traza': 'trz-1',
        },
        estadoDeCotizacion: 422,
      );
      expect(r.pasos, ['/billetera/cotizaciones']);
      expect(r.solicitudes, isEmpty);
      expect(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
        findsOneWidget,
      );
    },
  );
}
