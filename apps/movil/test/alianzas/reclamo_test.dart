import 'package:aportaya_movil/pantallas/alianzas/textos_del_reclamo.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// CU-162 · el comercio reclama una entrega sin código: qué ve y qué puede hacer quien compró.
/// DOBLE de publicidad con la forma del contrato 5.14.0.
void main() {
  final id = idDe(0x901);
  final ruta = '/publicidad/compras/$id/reclamo/respuesta';
  late Dio dio;
  late List<RequestOptions> respuestas;
  late Map<String, dynamic> compra;

  Map<String, dynamic> con(
    Map<String, dynamic> r, {
    String estado = 'RETENIDA',
  }) => miCompra(
    1,
    estado: estado,
    puedeCalificar: false,
    puedeRetirar: estado == 'RETENIDA',
    venceEn: '2027-01-01T15:00:00Z',
    sucursal: sucursal(1),
    reclamo: r,
  );

  setUp(() {
    final d = dobleDeLaTienda();
    dio = d.dio;
    respuestas = [];
    compra = con(reclamo());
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
    await montarTienda(
      t,
      dio,
      inicial: '/alianzas/tienda/mis-compras/$id',
      letra: letra,
    );
    await asentar(t);
  }

  Finder llave(String k) => find.byKey(ValueKey(k));

  Future<void> escribirYEnviar(WidgetTester t, String motivo) async {
    await t.ensureVisible(llave('reclamo-responder'));
    await t.tap(llave('reclamo-responder'));
    await asentar(t);
    await t.enterText(
      find.descendant(
        of: llave('reclamo-motivo'),
        matching: find.byType(EditableText),
      ),
      motivo,
    );
    await t.ensureVisible(find.text(TextosDelReclamo.enviar));
    await t.tap(find.text(TextosDelReclamo.enviar));
    await asentar(t);
  }

  testWidgets(
    'correcto: dice el plazo, que no responder no es perder, y sigue ofreciendo el código',
    (t) async {
      final asa = t.ensureSemantics();
      await montar(t);
      expect(find.text(TextosDelReclamo.chip), findsOneWidget);
      expect(find.text(TextosDelReclamo.titulo), findsOneWidget);
      expect(find.textContaining('hasta el 7 dic 2099'), findsOneWidget);
      expect(find.textContaining('no perdés por eso'), findsOneWidget);
      expect(llave('compra-codigo'), findsOneWidget);
      // Con un reclamo decide soporte: ni se cancela ni la plata vuelve sola.
      expect(llave('compra-cancelar'), findsNothing);
      expect(find.textContaining('la plata vuelve sola'), findsNothing);
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(textContrastGuideline));
      asa.dispose();
    },
  );

  testWidgets(
    'correcto: «No la recibí» manda el motivo una vez y se actualiza',
    (t) async {
      responderSegun(dio, ruta, metodo: 'POST', (o) {
        respuestas.add(o);
        compra = con(reclamo(miRespuestaEn: '2026-12-03T15:00:00Z'));
        return (200, <String, dynamic>{});
      });
      await montar(t);
      await escribirYEnviar(t, '  Fui el jueves y estaba cerrado.  ');
      final p = respuestas.single;
      expect(p.data, {'motivo': 'Fui el jueves y estaba cerrado.'});
      expect(p.headers['Idempotency-Key'], isNotEmpty);
      expect(llave('reclamo-responder'), findsNothing);
      expect(llave('reclamo-en-revision'), findsOneWidget);
      expect(find.textContaining('Ya nos contaste'), findsOneWidget);
    },
  );

  testWidgets('límite: con el plazo vencido todavía puede contar', (t) async {
    compra = con(reclamo(venceEn: '2020-01-07T15:00:00Z'));
    await montar(t);
    expect(find.textContaining(TextosDelReclamo.plazoVencido), findsOneWidget);
    expect(llave('reclamo-responder'), findsOneWidget);
  });

  testWidgets('límite: con letra al doble no desborda', (t) async {
    await montar(t, letra: 2);
    expect(t.takeException(), isNull);
    expect(find.text(TextosDelReclamo.titulo), findsOneWidget);
  });

  testWidgets(
    'límite: un estado que esta versión no conoce queda «en revisión»',
    (t) async {
      compra = con(reclamo(estado: 'ESCALADO'));
      await montar(t);
      expect(llave('reclamo-en-revision'), findsOneWidget);
      expect(llave('compra-cancelar'), findsNothing);
    },
  );

  for (final (resultado, estado, texto) in [
    ('A_FAVOR_DEL_NEGOCIO', 'PAGADA', TextosDelReclamo.delNegocio),
    ('A_FAVOR_DEL_CLIENTE', 'LIBERADA', TextosDelReclamo.delCliente),
    ('ENTREGADA_CON_CODIGO', 'PAGADA', null),
  ]) {
    testWidgets('límite: resuelto $resultado', (t) async {
      compra = con(
        reclamo(estado: 'RESUELTO', resultado: resultado),
        estado: estado,
      );
      await montar(t);
      expect(find.text(TextosDelReclamo.chip), findsNothing);
      if (texto == null) {
        expect(find.textContaining('Soporte'), findsNothing);
      } else {
        expect(find.text(texto), findsOneWidget);
      }
    });
  }

  for (final resultado in ['A_FAVOR_DEL_NEGOCIO', 'A_FAVOR_DEL_CLIENTE']) {
    testWidgets('límite: $resultado con la plata todavía apartada', (t) async {
      compra = con(reclamo(estado: 'RESUELTO', resultado: resultado));
      await montar(t);
      expect(llave('reclamo-aplicando'), findsOneWidget);
      expect(llave('compra-cancelar'), findsNothing);
      expect(find.textContaining('vuelve sola'), findsNothing);
    });
  }

  for (final (codigo, texto) in [
    ('AP-CU162-11', 'Ya nos contaste'),
    ('AP-CU162-12', 'ya se resolvió'),
  ]) {
    testWidgets('inválido: 409 $codigo lo dice y vuelve a mirar la compra', (
      t,
    ) async {
      var miradas = 0;
      responderSegun(dio, '/publicidad/compras/mias', (_) {
        miradas++;
        return (
          200,
          {
            'items': [compra],
            'proximoCursor': null,
          },
        );
      });
      responderSegun(dio, ruta, metodo: 'POST', (_) => (409, rechazo(codigo)));
      await montar(t);
      final antes = miradas;
      await escribirYEnviar(t, 'No me la dieron');
      expect(find.textContaining(texto), findsOneWidget);
      expect(miradas, greaterThan(antes));
    });
  }

  testWidgets('inválido: sin motivo no se manda y lo dice en el campo', (
    t,
  ) async {
    responderSegun(dio, ruta, metodo: 'POST', (o) {
      respuestas.add(o);
      return (200, <String, dynamic>{});
    });
    await montar(t);
    await escribirYEnviar(t, '   ');
    expect(respuestas, isEmpty);
    expect(find.text(TextosDelReclamo.motivoVacio), findsOneWidget);
  });

  testWidgets(
    'inválido: un corte conserva lo escrito y reintenta con la misma clave',
    (t) async {
      responderSegun(dio, ruta, metodo: 'POST', (o) {
        respuestas.add(o);
        return (503, rechazo('AP-INT-03'));
      });
      await montar(t);
      await escribirYEnviar(t, 'No me la dieron');
      expect(llave('reclamo-error'), findsOneWidget);
      expect(find.text('No me la dieron'), findsOneWidget);
      await t.tap(find.text(TextosDelReclamo.enviar));
      await asentar(t);
      expect(respuestas, hasLength(2));
      expect(
        respuestas.map((p) => p.headers['Idempotency-Key']).toSet(),
        hasLength(1),
      );
    },
  );
}
