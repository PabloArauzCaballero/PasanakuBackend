import 'package:dio/dio.dart';
import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/dominio/cu10_seguimiento_de_recarga.dart';
import 'package:aportaya_movil/pantallas/billetera/pantalla_qr_de_recarga.dart';

import '../comun.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _orden = 'fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2';
const _revision = 'Recibimos tu pago, lo estamos revisando.';

/// CU-174 · la orden que el banco cobró y no entró sola: no se puede invitar a pagar de nuevo.
Map<String, dynamic> orden(String estado, String? cobro) => {
  ...recargaConQrVigente(),
  'ordenRecargaId': _orden,
  'estado': estado,
  if (cobro != null)
    'cobroRecibido': {
      'estado': cobro,
      'monto': {'monto': '150.00', 'moneda': 'BOB'},
    },
};

void main() {
  Future<void> montar(
    WidgetTester tester, {
    required String estado,
    String? cobro,
  }) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/billetera/recargas/$_orden',
      (s) => s.reply(200, orden(estado, cobro)),
    );
    adaptador.onGet(
      '/billetera/$_cuenta/saldo',
      (s) => s.reply(
        200,
        ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
      ),
    );
    await tester.pumpWidget(
      conApp(
        const PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden),
        dio: dio,
      ),
    );
    await asentar(tester);
  }

  void sinFormaDePagar() {
    expect(
      find.bySemanticsLabel('Código QR para pagar tu recarga'),
      findsNothing,
    );
    expect(find.text('El QR vence en'), findsNothing);
    expect(find.text('Generar otro QR'), findsNothing);
  }

  for (final estado in ['PENDIENTE', 'EXPIRADA', 'ACREDITADA']) {
    testWidgets('en revisión manda sobre una orden $estado', (tester) async {
      // Aunque llegara un QR, en revisión no se muestra.
      await montar(tester, estado: estado, cobro: 'EN_REVISION');
      expect(find.text(_revision), findsOneWidget);
      expect(find.text('No pagues de nuevo.'), findsOneWidget);
      expect(find.text('Comprobante $_orden'), findsOneWidget);
      expect(find.textContaining('150'), findsWidgets);
      expect(find.text('Recargar mi billetera'), findsNothing);
      sinFormaDePagar();
    });
  }

  testWidgets('acreditado tras revisar: lo dice y deja recargar', (
    tester,
  ) async {
    await montar(tester, estado: 'PENDIENTE', cobro: 'ACREDITADO');
    expect(
      find.text('Revisamos tu pago y ya está en tu saldo.'),
      findsOneWidget,
    );
    expect(find.text(_revision), findsNothing);
    expect(find.text('Recargar mi billetera'), findsOneWidget);
    sinFormaDePagar();
  });

  testWidgets('no cobrado: lo dice, sin prometer plata', (tester) async {
    await montar(tester, estado: 'EXPIRADA', cobro: 'NO_COBRADO');
    expect(
      find.text('Revisamos tu pago: el banco no lo cobró.'),
      findsOneWidget,
    );
    expect(find.text(_revision), findsNothing);
    sinFormaDePagar();
  });

  for (final (estado, cobro) in [
    ('ACREDITADA', 'NO_COBRADO'),
    ('REVERSADA', 'NO_COBRADO'),
    ('REVERSADA', 'ACREDITADO'),
  ]) {
    testWidgets('orden $estado manda sobre un cobro $cobro', (tester) async {
      await montar(tester, estado: estado, cobro: cobro);
      expect(
        find.text('Revisamos tu pago: el banco no lo cobró.'),
        findsNothing,
      );
      expect(
        find.text('Revisamos tu pago y ya está en tu saldo.'),
        findsNothing,
      );
    });
  }

  for (final estado in ['EXPIRADA', 'ACREDITADA']) {
    testWidgets('en revisión con la orden $estado se actualiza sola, y para', (
      tester,
    ) async {
      var cobro = 'EN_REVISION';
      var consultas = 0;
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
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
            h.resolve(
              Response(
                requestOptions: o,
                statusCode: 200,
                data: orden(estado, cobro),
              ),
            );
          },
        ),
      );
      await tester.pumpWidget(
        conApp(
          const PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden),
          dio: dio,
          extra: [
            ritmoEnRevisionProvider.overrideWithValue((
              pausa: const Duration(seconds: 30),
              veces: 3,
            )),
          ],
        ),
      );
      await asentar(tester);
      expect(find.text(_revision), findsOneWidget);

      for (var i = 0; i < 6; i++) {
        await tester.pump(const Duration(seconds: 31));
        await asentar(tester);
      }
      // La primera consulta y tres más: tiene un fin.
      expect(consultas, 4);

      cobro = 'ACREDITADO';
      await tester.pumpWidget(const SizedBox());
      await tester.pumpWidget(
        conApp(
          const PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden),
          dio: dio,
        ),
      );
      await asentar(tester);
      expect(find.text(_revision), findsNothing);
    });
  }

  testWidgets('servidor sin el campo: la orden pendiente queda como antes', (
    tester,
  ) async {
    await montar(tester, estado: 'PENDIENTE');
    expect(
      find.bySemanticsLabel('Código QR para pagar tu recarga'),
      findsOneWidget,
    );
    expect(find.text(_revision), findsNothing);
  });
}
