import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cu11_mis_retiros.dart';
import 'package:aportaya_movil/pantallas/billetera/comprobante_de_retiro.dart';
import 'package:aportaya_movil/pantallas/billetera/motivo_de_transferencia.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_retiro.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

Widget _app(Widget hijo, Brightness b) => MaterialApp(
  theme: temaDesde(b == Brightness.dark ? Tokens.oscuro : Tokens.claro, b),
  home: Scaffold(body: SingleChildScrollView(child: hijo)),
);

RetiroPropio _retiro({String estado = 'EN_PROCESO', String costo = '5.00'}) =>
    RetiroPropio(
      ordenId: 'orden-sintetica',
      etapa: EtapaDeRetiro.desde(estado),
      costo: costo,
      neto: '495.00',
      moneda: 'BOB',
      entidadFinanciera: 'Banco de prueba',
      enmascarado: '•••• 4321',
    );

/// Un retiro se cuenta por lo que dijo el servidor: solo PAGADA es «acreditado» (regla 91.3). El
/// neto y el costo salen tal como llegaron. Datos sintéticos.
void main() {
  for (final b in Brightness.values) {
    testWidgets('correcto: dice dónde está, el neto y el costo (${b.name})', (
      tester,
    ) async {
      tester.view.physicalSize = const Size(360, 1000);
      tester.view.devicePixelRatio = 1;
      addTearDown(tester.view.reset);
      await tester.pumpWidget(_app(ComprobanteDeRetiro(retiro: _retiro()), b));
      await tester.pumpAndSettle();
      expect(find.text(TextosDeRetiro.enProceso), findsOneWidget);
      expect(find.text(TextosDeRetiro.enProcesoDetalle), findsOneWidget);
      expect(find.textContaining('495,00'), findsOneWidget);
      expect(find.textContaining('5,00'), findsWidgets);
      expect(find.text(TextosDeRetiro.pasoSolicitado), findsOneWidget);
      expect(find.text(TextosDeRetiro.pasoEnProceso), findsOneWidget);
      expect(find.text(TextosDeRetiro.pasoAcreditado), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }

  for (final (estado, titulo) in [
    ('PENDIENTE', TextosDeRetiro.solicitado),
    ('AUTORIZADA', TextosDeRetiro.solicitado),
    ('EN_PROCESO', TextosDeRetiro.enProceso),
    ('PAGADA', TextosDeRetiro.acreditado),
    ('RECHAZADA', TextosDeRetiro.rechazado),
    ('REVERSADA', TextosDeRetiro.devuelto),
    ('ALGO_NUEVO', TextosDeRetiro.desconocido),
  ]) {
    testWidgets('estado $estado → «$titulo»', (tester) async {
      await tester.pumpWidget(
        _app(
          ComprobanteDeRetiro(retiro: _retiro(estado: estado)),
          Brightness.light,
        ),
      );
      await tester.pumpAndSettle();
      expect(find.text(titulo), findsOneWidget);
      if (estado != 'PAGADA') {
        expect(find.text(TextosDeRetiro.acreditado), findsNothing);
      }
    });
  }

  testWidgets('límite: costo cero se muestra como cero, no se oculta', (
    tester,
  ) async {
    await tester.pumpWidget(
      _app(
        ComprobanteDeRetiro(retiro: _retiro(costo: '0.00')),
        Brightness.light,
      ),
    );
    await tester.pumpAndSettle();
    expect(find.textContaining('0,00'), findsOneWidget);
    expect(tester.takeException(), isNull);
  });

  test('inválido: el motivo de transferencia nombra lo primero que falta', () {
    String? motivo(String? monto, String destino, String concepto) =>
        motivoDeTransferencia(
          monto: monto,
          destino: destino,
          concepto: concepto,
        );
    expect(motivo(null, '', ''), 'Escribí cuánto querés transferir.');
    expect(motivo('5.00', '', 'Pan'), 'Indicá a quién le transferís.');
    expect(motivo('5.00', 'ana', 'Pan'), isNull);
    expect(
      motivo('0.00', 'ana', 'Pan'),
      'El importe tiene que ser mayor que cero.',
    );
    expect(motivo('5.00', 'ana', '  '), 'Escribí un concepto.');
    expect(motivo('5.00', 'ana', 'a' * 140), isNull);
    expect(motivo('5.00', 'ana', 'a' * 141), contains('hasta 140'));
    expect(motivo('5.00', 'ana', 'Pan\u0007'), contains('no se puede mandar'));
  });
}
