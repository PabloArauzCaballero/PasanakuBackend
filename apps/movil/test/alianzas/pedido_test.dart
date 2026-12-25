import 'package:aportaya_diseno/atomos/codigo_q_r.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/cu167_codigo_de_entrega.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_de_mis_compras.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H4 · el seguimiento de una compra, el código de entrega (CU-167) y la cancelación (CU-139),
/// contra el DOBLE de publicidad 3.0.0.
final _id = idDe(0x901);
final _ruta = '/alianzas/tienda/mis-compras/$_id';
final _rutaCancelar = '/publicidad/compras/$_id/cancelacion';
final _rutaCodigo = '/publicidad/compras/$_id/codigo-de-entrega';

Map<String, dynamic> _retenida() => miCompra(
  1,
  estado: 'RETENIDA',
  puedeCalificar: false,
  puedeRetirar: true,
  venceEn: '2027-01-01T15:00:00Z',
  sucursal: sucursal(1),
);

void main() {
  late Dio dio;
  late List<RequestOptions> pedidos;
  late Map<String, dynamic> compra;

  setUp(() {
    final d = dobleDeLaTienda();
    dio = d.dio;
    pedidos = d.pedidos;
    compra = _retenida();
    responderSegun(
      dio,
      '/publicidad/compras/mias',
      (_) => (
        200,
        {
          'items': [compra],
          'proximoCursor': null,
        },
      ),
    );
  });

  Future<void> montar(WidgetTester t, {double letra = 1}) async {
    await montarTienda(t, dio, inicial: _ruta, letra: letra);
    await asentar(t);
  }

  group('seguimiento', () {
    testWidgets(
      'correcto: retenida dice dónde está la plata, dónde retirar y hasta cuándo',
      (t) async {
        final asa = t.ensureSemantics();
        await montar(t);
        expect(
          find.bySemanticsLabel(RegExp('^Plata apartada, hecho')),
          findsOneWidget,
        );
        expect(
          find.bySemanticsLabel(RegExp('^Retirala, en curso')),
          findsOneWidget,
        );
        expect(find.text('Sucursal Centro'), findsOneWidget);
        expect(find.textContaining('la plata vuelve sola'), findsOneWidget);
        expect(find.byKey(const ValueKey('compra-codigo')), findsOneWidget);
        expect(find.byKey(const ValueKey('compra-cancelar')), findsOneWidget);
        expect(find.byKey(const ValueKey('compra-mensaje')), findsOneWidget);
        await expectLater(t, meetsGuideline(androidTapTargetGuideline));
        await expectLater(t, meetsGuideline(textContrastGuideline));
        asa.dispose();
      },
    );

    for (final (estado, texto) in [
      ('PENDIENTE_RETENCION', TextosDeMisCompras.pasoAPagar),
      ('RECHAZADA', TextosDeMisCompras.rechazadaDetalle),
      ('LIBERADA', TextosDeMisCompras.liberadaDetalle),
      ('ENTREGA_CONFIRMADA', TextosDeMisCompras.pasoEntrega),
      ('PAGADA', TextosDeMisCompras.pasoEntrega),
      ('PAGO_FALLIDO', TextosDeMisCompras.pasoEntrega),
    ]) {
      testWidgets(
        'límite: $estado tiene su texto y no ofrece código ni cancelar',
        (t) async {
          compra = miCompra(1, estado: estado, puedeRetirar: true);
          await montar(t);
          expect(find.text(texto), findsOneWidget);
          expect(find.byKey(const ValueKey('compra-codigo')), findsNothing);
          if (estado == 'PENDIENTE_RETENCION') {
            expect(find.textContaining('Salió de tu saldo'), findsNothing);
          }
          expect(find.byKey(const ValueKey('compra-cancelar')), findsNothing);
        },
      );
    }

    testWidgets(
      'límite: servidor 2.0.0, sin sucursal ni código → acordar por mensaje',
      (t) async {
        compra = miCompra(1, estado: 'RETENIDA', puedeCalificar: false);
        await montar(t, letra: 2);
        expect(find.byKey(const ValueKey('compra-codigo')), findsNothing);
        expect(find.textContaining('Escribile al comercio'), findsOneWidget);
        expect(t.takeException(), isNull);
      },
    );

    testWidgets('inválido: una compra que no es de la persona no se muestra', (
      t,
    ) async {
      compra = miCompra(7);
      await montar(t);
      expect(find.text('No encontramos esta compra'), findsOneWidget);
    });
  });

  testWidgets('límite: una compra vieja se busca página por página', (t) async {
    responderSegun(
      dio,
      '/publicidad/compras/mias',
      (o) => o.queryParameters['cursor'] == null
          ? (
              200,
              {
                'items': [miCompra(8)],
                'proximoCursor': 'p2',
              },
            )
          : (
              200,
              {
                'items': [compra],
                'proximoCursor': null,
              },
            ),
    );
    await montar(t);
    expect(find.text('Compra sintética 1'), findsOneWidget);
    expect(find.text('Plata apartada'), findsOneWidget);
  });

  group('código de entrega', () {
    Future<void> abrir(WidgetTester t) async {
      await montar(t);
      await t.tap(find.byKey(const ValueKey('compra-codigo')));
      await asentar(t);
    }

    testWidgets(
      'correcto: QR y dígitos en dos grupos, sin Idempotency-Key ni código en la dirección',
      (t) async {
        responderSegun(
          dio,
          _rutaCodigo,
          metodo: 'POST',
          (_) => (
            201,
            codigoDeEntrega(
              vence: DateTime.now().add(const Duration(minutes: 10)),
            ),
          ),
        );
        await abrir(t);
        expect(find.text('4820 1937'), findsOneWidget);
        expect(
          t.widget<CodigoQR>(find.byType(CodigoQR)).contenido,
          'APORTAYA:ENTREGA:1:$_id:48201937',
        );
        expect(find.textContaining('con la compra en la mano'), findsOneWidget);
        await t.tap(find.text('Listo'));
        await asentar(t);
        expect(find.text('4820 1937'), findsNothing);
      },
    );

    testWidgets(
      'límite: al vencer lo tapa y ofrece otro, que se pide de nuevo',
      (t) async {
        var emitidos = 0;
        final claves = <Object?>[];
        responderSegun(dio, _rutaCodigo, metodo: 'POST', (o) {
          emitidos++;
          claves.add(o.headers['Idempotency-Key']);
          return (
            201,
            emitidos == 1
                ? codigoDeEntrega(
                    vence: DateTime.now().subtract(const Duration(seconds: 1)),
                  )
                : codigoDeEntrega(
                    vence: DateTime.now().add(const Duration(minutes: 10)),
                    codigo: '11112222',
                  ),
          );
        });
        await abrir(t);
        expect(find.byKey(const ValueKey('codigo-vencido')), findsOneWidget);
        expect(find.byType(CodigoQR), findsNothing);
        await t.tap(find.text('Pedir otro código'));
        await asentar(t);
        expect(find.text('1111 2222'), findsOneWidget);
        expect(emitidos, 2);
        expect(claves, [null, null]);
        await t.tap(find.text('Listo'));
        await asentar(t);
      },
    );

    testWidgets(
      'cuando el comercio confirma, la hoja se cierra sola y lo dice',
      (t) async {
        responderSegun(
          dio,
          _rutaCodigo,
          metodo: 'POST',
          (_) => (
            201,
            codigoDeEntrega(
              vence: DateTime.now().add(const Duration(minutes: 10)),
            ),
          ),
        );
        await abrir(t);
        compra = miCompra(
          1,
          estado: 'PAGADA',
          entregadaEn: '2026-12-25T15:00:00Z',
        );
        await t.pump(cadaCuantoSeMiraLaEntrega);
        await asentar(t);
        expect(find.byKey(const ValueKey('hoja-del-codigo')), findsNothing);
        expect(find.text(TextosDeMisCompras.codigoListo), findsOneWidget);
        expect(find.text('Entregada y pagada'), findsOneWidget);
      },
    );

    testWidgets('límite: un corte mientras se muestra el código no tapa nada', (
      t,
    ) async {
      responderSegun(
        dio,
        _rutaCodigo,
        metodo: 'POST',
        (_) => (
          201,
          codigoDeEntrega(
            vence: DateTime.now().add(const Duration(minutes: 10)),
          ),
        ),
      );
      await abrir(t);
      responderSegun(
        dio,
        '/publicidad/compras/mias',
        (_) => (500, rechazo('AP-INT-01')),
      );
      await t.pump(cadaCuantoSeMiraLaEntrega);
      await asentar(t);
      expect(find.text('4820 1937'), findsOneWidget);
      await t.tap(find.text('Listo'));
      await asentar(t);
      expect(find.text('Plata apartada'), findsOneWidget);
    });

    testWidgets('inválido: 503 AP-CU167-05 dice que la plata sigue apartada', (
      t,
    ) async {
      responderSegun(
        dio,
        _rutaCodigo,
        metodo: 'POST',
        (_) => (503, rechazo('AP-CU167-05')),
      );
      await abrir(t);
      expect(find.textContaining('Tu plata sigue apartada'), findsOneWidget);
      expect(find.byType(CodigoQR), findsNothing);
      expect(find.textContaining('texto crudo'), findsNothing);
      await t.tap(find.text('Listo'));
      await asentar(t);
    });
  });

  group('cancelar', () {
    Future<void> abrir(WidgetTester t) async {
      await montar(t);
      await t.tap(find.byKey(const ValueKey('compra-cancelar')));
      await asentar(t);
    }

    Map<String, dynamic> salida() => {
      'compraId': _id,
      'publicacionId': idDe(1),
      'estado': 'LIBERADA',
      'monto': {'monto': '120.50', 'moneda': 'BOB'},
      'venceEn': null,
    };

    testWidgets('correcto: dice cuánto vuelve; al confirmar queda cancelada', (
      t,
    ) async {
      responderSegun(dio, _rutaCancelar, metodo: 'POST', (_) {
        compra = miCompra(1, estado: 'LIBERADA', puedeCalificar: false);
        return (200, salida());
      });
      await abrir(t);
      expect(find.textContaining('Te devolvemos Bs 120,50'), findsOneWidget);
      expect(find.text('Cancelar'), findsNothing, reason: 'sería ambiguo');
      await t.tap(find.text('Sí, cancelar la compra'));
      await asentar(t);
      expect(find.text(TextosDeMisCompras.cancelada), findsOneWidget);
      expect(find.text(TextosDeMisCompras.liberadaDetalle), findsOneWidget);
    });

    testWidgets('«No» no manda nada', (t) async {
      await abrir(t);
      await t.tap(find.text('No, seguir con la compra'));
      await asentar(t);
      expect(pedidos.where((p) => p.method == 'POST'), isEmpty);
    });

    testWidgets('límite: tras un 503, el reintento usa la MISMA clave', (
      t,
    ) async {
      final claves = <Object?>[];
      responderSegun(dio, _rutaCancelar, metodo: 'POST', (o) {
        claves.add(o.headers['Idempotency-Key']);
        return claves.length == 1
            ? (503, rechazo('AP-CU139-09'))
            : (200, salida());
      });
      await abrir(t);
      await t.tap(find.text('Sí, cancelar la compra'));
      await asentar(t);
      expect(find.byKey(const ValueKey('cancelar-error')), findsOneWidget);
      await t.tap(find.text('Sí, cancelar la compra'));
      await asentar(t);
      expect(claves, hasLength(2));
      expect(claves[0], isNotNull);
      expect(claves[0], claves[1]);
    });

    testWidgets(
      'inválido: el comercio ya había confirmado → lo dice y muestra el estado real',
      (t) async {
        responderSegun(dio, _rutaCancelar, metodo: 'POST', (_) {
          compra = miCompra(1, estado: 'PAGADA');
          return (422, rechazo('AP-CU139-06'));
        });
        await abrir(t);
        await t.tap(find.text('Sí, cancelar la compra'));
        await asentar(t);
        expect(find.byKey(const ValueKey('cancelar-error')), findsOneWidget);
        expect(find.text('Entregada y pagada'), findsOneWidget);
      },
    );
  });
}
