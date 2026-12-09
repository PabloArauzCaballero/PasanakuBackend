import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_movil/pantallas/billetera/cobro_de_recarga.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/pantallas/billetera/pantalla_qr_de_recarga.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_recargar.dart';

import '../comun.dart';

const cuenta = '11111111-1111-4111-8111-111111111111';
const orden = 'fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2';

/// H5.S2.M3 y M4 · la pantalla de la orden con sus estados y los resultados.
late List<String> ordenDeLlamadas;

void main() {
  Future<int> montar(
    WidgetTester tester, {
    required int estado,
    required Map<String, dynamic> cuerpo,
    SalidaRecarga? enCobro,
  }) async {
    final (:dio, :adaptador) = dioSimulado();
    var lecturasDeSaldo = 0;
    ordenDeLlamadas = [];
    dio.interceptors.add(
      InterceptorsWrapper(
        onRequest: (o, h) {
          ordenDeLlamadas.add(o.path);
          if (o.path == '/billetera/$cuenta/saldo') lecturasDeSaldo++;
          h.next(o);
        },
      ),
    );
    adaptador.onGet(
      '/billetera/recargas/$orden',
      (s) => s.reply(estado, cuerpo),
    );
    adaptador.onGet(
      '/billetera/$cuenta/saldo',
      (s) => s.reply(
        200,
        ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
      ),
    );
    await tester.pumpWidget(
      conApp(
        const PantallaQrDeRecarga(cuentaId: cuenta, ordenId: orden),
        dio: dio,
      ),
    );
    await asentar(tester);
    return lecturasDeSaldo;
  }

  Map<String, dynamic> orden_(String estado, {int minutos = 10}) => {
    ...recargaConQrVigente(minutos: minutos),
    'ordenRecargaId': orden,
    'estado': estado,
  };

  testWidgets('con datos: PENDIENTE muestra el QR y cuánto falta', (
    tester,
  ) async {
    await montar(tester, estado: 200, cuerpo: orden_('PENDIENTE'));
    expect(
      find.bySemanticsLabel('Código QR para pagar tu recarga'),
      findsOneWidget,
    );
    expect(find.text('El QR vence en'), findsOneWidget);
  });

  testWidgets('acreditada: lo dice y vuelve a LEER el saldo (no lo suma)', (
    tester,
  ) async {
    final lecturas = await montar(
      tester,
      estado: 200,
      cuerpo: orden_('ACREDITADA'),
    );
    expect(find.text('Tu recarga se acreditó.'), findsWidgets);
    expect(
      find.bySemanticsLabel('Código QR para pagar tu recarga'),
      findsNothing,
    );
    expect(lecturas, greaterThanOrEqualTo(1));
    expect(
      ordenDeLlamadas.lastIndexOf('/billetera/$cuenta/saldo'),
      greaterThan(ordenDeLlamadas.indexOf('/billetera/recargas/$orden')),
      reason: 'el saldo se lee DESPUÉS de saber que se acreditó',
    );
  });

  testWidgets('rechazada: motivo en llano, sin QR y con «Generar otro QR»', (
    tester,
  ) async {
    await montar(tester, estado: 200, cuerpo: orden_('RECHAZADA'));
    expect(find.text('No pudimos acreditar esta recarga.'), findsOneWidget);
    expect(find.text('Generar otro QR'), findsOneWidget);
    expect(
      find.bySemanticsLabel('Código QR para pagar tu recarga'),
      findsNothing,
    );
  });

  testWidgets('vencida (EXPIRADA): lo dice y ofrece otro QR', (tester) async {
    await montar(tester, estado: 200, cuerpo: orden_('EXPIRADA'));
    expect(find.text('Este QR venció.'), findsOneWidget);
    expect(find.text('Generar otro QR'), findsOneWidget);
  });

  testWidgets(
    'vencida por la cuenta regresiva aunque el servidor siga en PENDIENTE',
    (tester) async {
      await montar(
        tester,
        estado: 200,
        cuerpo: orden_('PENDIENTE', minutos: -1),
      );
      expect(find.text('Este QR venció.'), findsOneWidget);
    },
  );

  testWidgets('vacío: la orden no existe, orienta y ofrece recargar', (
    tester,
  ) async {
    await montar(
      tester,
      estado: 404,
      cuerpo: {'codigo': 'AP-CU10-09', 'mensaje': 'x', 'trazaId': 't'},
    );
    expect(find.text('No encontramos esa recarga'), findsOneWidget);
    expect(find.text('Recargar mi billetera'), findsOneWidget);
  });

  testWidgets('error: explica y ofrece reintentar, sin el texto crudo', (
    tester,
  ) async {
    await montar(
      tester,
      estado: 500,
      cuerpo: {
        'codigo': 'AP-X',
        'mensaje': 'NullPointerException en X',
        'trazaId': 't',
      },
    );
    expect(find.textContaining('NullPointer'), findsNothing);
    expect(find.text('Volver a intentar'), findsOneWidget);
  });

  testWidgets(
    'AP-CU10-01 al cotizar: mensaje propio y salida «Subir mi nivel»',
    (tester) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onPost(
        '/billetera/cotizaciones',
        (s) => s.reply(422, {
          'codigo': 'AP-CU10-01',
          'mensaje': 'x',
          'trazaId': 't',
        }),
      );
      await tester.pumpWidget(
        conApp(const PantallaRecargar(cuentaId: cuenta), dio: dio),
      );
      await tester.pump();
      await tester.enterText(find.byType(TextField).first, '9.999,00');
      await tester.pump();
      await tester.tap(
        find.widgetWithText(FilledButton, 'Ver cuánto se acredita'),
      );
      await asentar(tester);
      expect(
        find.textContaining('supera el límite de recarga'),
        findsOneWidget,
      );
      expect(find.text('Subir mi nivel de verificación'), findsOneWidget);
    },
  );
}
