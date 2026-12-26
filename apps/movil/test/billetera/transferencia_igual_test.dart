import 'package:aportaya_movil/pantallas/billetera/pantalla_transferir.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../comun_retiro.dart';

/// Condición 286: una transferencia igual a una reciente pide confirmar. El servidor es un DOBLE
/// declarado de nucleo-financiero 3.46.0: avisa con `AP-CU12-25` sin mover nada ni gastar la
/// evidencia, y con `esOtro: true` la hace. Datos SINTÉTICOS.
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _destino = '7d7d7d7d-1111-4111-8111-7d7d7d7d7d7d';

typedef _Pedido = ({String clave, Map<String, dynamic> cuerpo});

void main() {
  late List<_Pedido> pedidos;
  late Map<String, int> hechas;
  late int codigos;

  /// Hace cuánto salió la igual; `null` si no hay.
  late Duration? hayUnaIgual;
  late bool listaDeMovimientosLaMuestra;
  late bool perderLaRespuestaDeLaConfirmada;

  setUp(() {
    pedidos = [];
    hechas = {};
    codigos = 0;
    hayUnaIgual = const Duration(minutes: 3, seconds: 5);
    listaDeMovimientosLaMuestra = false;
    perderLaRespuestaDeLaConfirmada = false;
  });

  Map<String, dynamic> bs(String m) => {'monto': m, 'moneda': 'BOB'};

  void servidor(RequestOptions o, RequestInterceptorHandler h) {
    final igual = hayUnaIgual == null
        ? null
        : DateTime.now().toUtc().subtract(hayUnaIgual!).toIso8601String();
    if (o.path == '/sesiones/desafios') codigos++;
    if (o.path == '/billetera/$_cuenta/movimientos') {
      return h.resolve(
        Response(
          requestOptions: o,
          statusCode: 200,
          data: {
            'cuentaId': _cuenta,
            'movimientos': [
              if (igual != null && listaDeMovimientosLaMuestra)
                {
                  'id': _destino,
                  'sentido': 'DEBITO',
                  'monto': bs('25.50'),
                  'saldoDisponiblePosterior': bs('100.00'),
                  'saldoRetenidoPosterior': bs('0.00'),
                  'glosa': 'Almuerzo',
                  'registradoEn': igual,
                },
            ],
          },
        ),
      );
    }
    if (o.path != '/billetera/transferencias') return h.next(o);
    final cuerpo = Map<String, dynamic>.from(o.data as Map);
    final clave = o.headers['Idempotency-Key'] as String;
    pedidos.add((clave: clave, cuerpo: cuerpo));
    if (!hechas.containsKey(clave) &&
        igual != null &&
        cuerpo['esOtro'] != true) {
      return h.reject(
        DioException.badResponse(
          statusCode: 422,
          requestOptions: o,
          response: Response(
            requestOptions: o,
            statusCode: 422,
            data: {
              'codigo': 'AP-CU12-25',
              'mensaje': 'texto crudo del servidor',
              'trazaId': 't',
              'detalle': {'transaccionId': _destino, 'ejecutadaEn': igual},
            },
          ),
        ),
        true,
      );
    }
    hechas.update(clave, (n) => n + 1, ifAbsent: () => 1);
    if (cuerpo['esOtro'] == true && perderLaRespuestaDeLaConfirmada) {
      perderLaRespuestaDeLaConfirmada = false;
      return h.reject(
        DioException.connectionError(requestOptions: o, reason: 'corte'),
        true,
      );
    }
    h.next(o);
  }

  Future<void> transferir(WidgetTester t) async {
    t.view.physicalSize = const Size(412, 1400);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final (:dio, :adaptador) = dioSimulado();
    dio.interceptors.insert(0, InterceptorsWrapper(onRequest: servidor));
    conSegundoFactor(adaptador);
    adaptador
      ..onPost(
        '/billetera/transferencias/destino',
        (s) => s.reply(200, {
          'destinoDeConfirmacion': _destino,
          'destinatario': '****4321',
        }),
      )
      ..onPost(
        '/billetera/transferencias',
        (s) => s.reply(
          201,
          ejemplo('nucleo-financiero', 'transferirSaldo', 'ok')['cuerpo'],
        ),
      );
    await t.pumpWidget(
      conApp(
        const PantallaTransferir(cuentaOrigenId: _cuenta),
        dio: dio,
        movimientoReducido: true,
      ),
    );
    await asentar(t);
    await teclearMonto(t, '25,50');
    await t.enterText(find.byType(TextField).at(1), 'maria.lopez');
    await t.enterText(find.byType(TextField).at(2), 'Almuerzo');
    await t.pump();
    await t.tap(find.widgetWithText(FilledButton, 'Transferir'));
    await asentar(t);
    if (hayUnaIgual != null && listaDeMovimientosLaMuestra) {
      await t.tap(find.text('Sí, es otro pago'));
      await asentar(t);
    }
    await t.tap(find.text('Confirmar transferencia'));
    await asentar(t);
    await escribirCodigo(t);
  }

  final pregunta = find.text('¿Es otra transferencia?');

  testWidgets(
    'hay una igual: pregunta sin mover nada, y confirmar usa la misma clave y el mismo código',
    (t) async {
      await transferir(t);
      expect(pregunta, findsOneWidget);
      expect(
        find.text(
          'Ya transferiste Bs 25,50 a maria.lopez · ****4321 hace 3 minutos.',
        ),
        findsOneWidget,
      );
      expect(find.textContaining('texto crudo'), findsNothing);
      expect(hechas, isEmpty);
      expect(pedidos.single.cuerpo.containsKey('esOtro'), isFalse);

      await t.tap(find.text('Sí, es otra transferencia'));
      await asentar(t);
      expect(find.text('Transferencia hecha'), findsOneWidget);
      expect(pedidos, hasLength(2));
      expect(pedidos.map((p) => p.clave).toSet(), hasLength(1));
      expect(pedidos.last.cuerpo, {...pedidos.first.cuerpo, 'esOtro': true});
      expect(codigos, 1);
      expect(hechas, hasLength(1));
    },
  );

  testWidgets('decir que es la misma no manda nada y deja lo escrito', (
    t,
  ) async {
    await transferir(t);
    await t.tap(find.text('Cancelar'));
    await asentar(t);
    expect(pedidos, hasLength(1));
    expect(hechas, isEmpty);
    expect(find.text('maria.lopez'), findsWidgets);
    expect(find.text('No sabemos si la transferencia salió'), findsNothing);
    expect(find.widgetWithText(FilledButton, 'Transferir'), findsOneWidget);
  });

  testWidgets('sin una igual no pregunta', (t) async {
    hayUnaIgual = null;
    await transferir(t);
    expect(pregunta, findsNothing);
    expect(pedidos, hasLength(1));
    expect(find.text('Transferencia hecha'), findsOneWidget);
  });

  testWidgets(
    'haber visto antes del código que salió ese importe no contesta por esta persona: se pregunta',
    (t) async {
      listaDeMovimientosLaMuestra = true;
      await transferir(t);
      expect(pregunta, findsOneWidget);
      expect(hechas, isEmpty);
      expect(pedidos.single.cuerpo.containsKey('esOtro'), isFalse);
      await t.tap(find.text('Sí, es otra transferencia'));
      await asentar(t);
      expect(pedidos.last.cuerpo['esOtro'], isTrue);
      expect(hechas, hasLength(1));
      expect(find.text('Transferencia hecha'), findsOneWidget);
    },
  );

  testWidgets(
    'confirmada y sin respuesta: comprobar es la misma y no transfiere dos veces',
    (t) async {
      perderLaRespuestaDeLaConfirmada = true;
      await transferir(t);
      await t.tap(find.text('Sí, es otra transferencia'));
      await asentar(t);
      expect(find.text('No sabemos si la transferencia salió'), findsOneWidget);
      await t.tap(find.text('Comprobar la transferencia'));
      await asentar(t);
      expect(pregunta, findsNothing);
      expect(find.text('Transferencia hecha'), findsOneWidget);
      expect(pedidos.map((p) => p.clave).toSet(), hasLength(1));
      expect(hechas, hasLength(1));
      expect(codigos, 1);
    },
  );
}
