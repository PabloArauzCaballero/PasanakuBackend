import 'package:aportaya_movil/dominio/cu11_seguimiento_de_retiro.dart';
import 'package:aportaya_movil/pantallas/billetera/seguimiento_de_retiro.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';
const _orden = '55555555-5555-4555-8555-555555555555';
const _ruta = '/billetera/$_cuenta/retiros/$_orden';
const _desembolso = '/pagos-de-prueba/retiros/$_orden/desembolso';

/// CU-11 · seguir un retiro contra un DOBLE declarado de `verMiRetiro` (regla 65).
void main() {
  late List<String> estados;
  late List<RequestOptions> pedidos;

  Future<void> montar(
    WidgetTester t, {
    int codigo = 200,
    bool pagosDePrueba = false,
    int estadoDelDesembolso = 200,
  }) async {
    t.view.physicalSize = const Size(412, 1600);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    pedidos = [];
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          pedidos.add(o);
          h.next(o);
        },
      ),
    );
    adaptador
      ..onGet(
        _ruta,
        (s) => codigo != 200
            ? s.reply(codigo, {
                'codigo': 'AP-CU11-16',
                'mensaje': 'x',
                'trazaId': 't',
              })
            : s.replyCallback(200, (_) {
                final e = estados.length > 1 ? estados.removeAt(0) : estados[0];
                return miRetiroJson(estado: e);
              }),
      )
      ..onPost(
        _desembolso,
        (s) => estadoDelDesembolso == 200
            ? s.reply(
                200,
                miRetiroJson(
                  estado: 'PAGADA',
                  resueltoEn: '2026-12-25T14:09:00Z',
                ),
              )
            : s.reply(estadoDelDesembolso, {
                'codigo': 'AP-VAL-05',
                'mensaje': 'x',
                'trazaId': 't',
              }),
      );
    await t.pumpWidget(
      conApp(
        const PantallaDeSeguimientoDeRetiro(
          retiro: (cuentaId: _cuenta, ordenId: _orden),
        ),
        dio: dio,
        movimientoReducido: true,
        pagosDePrueba: pagosDePrueba,
        extra: [
          esperasDeRetiroProvider.overrideWithValue(const [
            Duration(seconds: 3),
          ]),
        ],
      ),
    );
    await asentar(t);
  }

  int consultas() => pedidos.where((o) => o.path == _ruta).length;

  testWidgets(
    'correcto: solicitado → en proceso → acreditado, y deja de preguntar',
    (t) async {
      estados = ['AUTORIZADA', 'EN_PROCESO', 'PAGADA'];
      await montar(t);
      expect(find.text('Retiro solicitado'), findsOneWidget);
      expect(find.text('Banco de prueba · •••• 4321'), findsOneWidget);
      await t.pump(const Duration(seconds: 3));
      await asentar(t);
      expect(find.text('Tu retiro está en proceso'), findsOneWidget);
      expect(find.text('Retiro acreditado'), findsNothing);
      await t.pump(const Duration(seconds: 3));
      await asentar(t);
      expect(find.text('Retiro acreditado'), findsOneWidget);
      expect(find.text('Actualizar'), findsNothing);
      final hechas = consultas();
      await t.pump(const Duration(minutes: 5));
      expect(consultas(), hechas);
    },
  );

  testWidgets('límite: «Actualizar» pregunta en el momento', (t) async {
    estados = ['EN_PROCESO', 'RECHAZADA'];
    await montar(t);
    await t.tap(find.text('Actualizar'));
    await asentar(t);
    expect(find.text('El retiro no salió'), findsOneWidget);
    expect(find.textContaining('volvió a tu saldo disponible'), findsOneWidget);
    // Vuelve el monto entero, no el neto, y no hay costo que mostrar.
    expect(
      find.bySemanticsLabel(RegExp('Volvió a tu saldo.*50')),
      findsWidgets,
    );
    expect(find.text('Costo del retiro'), findsNothing);
  });

  testWidgets(
    'límite: un banco lento no deja la app preguntando para siempre',
    (t) async {
      estados = ['EN_PROCESO'];
      await montar(t);
      for (var i = 0; i < consultasSolas + 10; i++) {
        await t.pump(const Duration(seconds: 4));
      }
      expect(consultas(), consultasSolas + 1);
      expect(find.text('Actualizar'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: un estado que la app no conoce no se da por acreditado',
    (t) async {
      estados = ['ESTADO_NUEVO'];
      await montar(t);
      expect(find.text('Estamos revisando tu retiro'), findsOneWidget);
      await t.pumpWidget(const SizedBox());
    },
  );

  testWidgets('inválido: ajeno o inexistente (404) orienta', (t) async {
    estados = ['PAGADA'];
    await montar(t, codigo: 404);
    expect(find.text('No encontramos ese retiro'), findsOneWidget);
  });

  group('desembolso simulado', () {
    testWidgets('sin la bandera no existe', (t) async {
      estados = ['EN_PROCESO'];
      await montar(t);
      expect(find.text('Entorno de prueba'), findsNothing);
      await t.pumpWidget(const SizedBox());
    });

    testWidgets('rotulado como prueba; acredita por el servidor', (t) async {
      estados = ['EN_PROCESO'];
      await montar(t, pagosDePrueba: true);
      expect(find.text('Entorno de prueba'), findsOneWidget);
      await t.tap(find.text('Simular acreditación'));
      await asentar(t);
      final p = pedidos.singleWhere((o) => o.path == _desembolso);
      expect(p.data, {'resultado': 'PAGADO'});
      expect(p.headers['Idempotency-Key'], isNotNull);
      expect(find.text('Retiro acreditado'), findsOneWidget);
      expect(find.text('Entorno de prueba'), findsNothing);
    });

    testWidgets('si el servidor no simula (404) lo dice y nada cambia', (
      t,
    ) async {
      estados = ['EN_PROCESO'];
      await montar(t, pagosDePrueba: true, estadoDelDesembolso: 404);
      await t.tap(find.text('Simular acreditación'));
      await asentar(t);
      expect(find.text('Este servidor no simula retiros.'), findsOneWidget);
      expect(find.text('Tu retiro está en proceso'), findsOneWidget);
      await t.pumpWidget(const SizedBox());
    });
  });
}
