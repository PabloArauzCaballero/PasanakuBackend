import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show
        Dinero,
        DineroMonedaEnum,
        MovimientoBilletera,
        MovimientoBilleteraSentidoEnum;
import 'package:aportaya_diseno/atomos/campo_de_seleccion.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/billetera/lista_de_movimientos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/reclamo_propio.dart';
import 'package:aportaya_movil/pantallas/pasanaku/textos_del_reclamo.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../../comun.dart';
import 'apoyo.dart';

/// CU-52 contra `ingresarReclamoPropio` del cliente generado, con los interceptores
/// reales y un servidor simulado que contesta lo que la prueba le pone en la cola.
class _Servidor extends Interceptor {
  final respuestas = <(int, Object)>[];
  final pedidos = <RequestOptions>[];
  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    if (!o.path.endsWith('/reclamos/propios')) return h.next(o);
    pedidos.add(o);
    final (estado, cuerpo) = respuestas.removeAt(0);
    final r = Response<Object?>(
      requestOptions: o,
      statusCode: estado,
      data: cuerpo,
    );
    estado < 400
        ? h.resolve(r)
        : h.reject(
            DioException(
              requestOptions: o,
              response: r,
              type: DioExceptionType.badResponse,
            ),
            true,
          );
  }
}

const _hecho = {
  'reclamoId': '00000000-0000-4000-8000-0000000000d1',
  'codigo': 'REC-2026-000123',
  'estado': 'INGRESADO',
  'plazoRespuesta': '2026-12-29T03:00:00Z',
  'diasHabilesPlazo': 5,
};
Map<String, Object?> _error(String codigo) => {
  'codigo': codigo,
  'mensaje': 'crudo',
  'detalle': <String, Object?>{},
  'trazaId': 't-1',
};

void main() {
  late _Servidor servidor;
  late Dio dio;
  setUp(() {
    dio = dioSimulado().dio;
    servidor = _Servidor();
    // Antes de la traducción de errores: el rechazo pasa por los interceptores reales.
    dio.interceptors.insert(0, servidor);
  });

  Future<void> abrir(WidgetTester t) async {
    tamano(t, const Size(360, 800));
    await t.pumpWidget(
      montarSoporte('/pasanaku/reclamos/nuevo', api: ApiFalsa(), dio: dio),
    );
    await t.pumpAndSettle();
  }

  Future<void> enviar(WidgetTester t) async {
    await t.tap(find.text(TextosDelReclamo.enviar));
    await t.pumpAndSettle();
  }

  Future<void> elegir(WidgetTester t, Type campo, String opcion) async {
    await t.ensureVisible(find.byType(campo));
    await t.pumpAndSettle();
    await t.tap(find.byType(campo));
    await t.pumpAndSettle();
    await t.tap(find.text(opcion, findRichText: true).last);
    await t.pumpAndSettle();
  }

  Future<void> escribir(WidgetTester t, int i, String texto) async {
    final f = find
        .byWidgetPredicate((w) => w is TextField && !w.readOnly)
        .at(i);
    await t.ensureVisible(f);
    await t.enterText(f, texto);
    await t.pumpAndSettle();
  }

  Future<void> completar(WidgetTester t) async {
    await elegir(t, CampoDeSeleccion<CategoriaDeReclamo>, 'Me cobraron de más');
    await elegir(t, CampoDeSeleccion<ProductoReclamado>, 'Mi billetera');
    await escribir(t, 0, 'Me descontaron dos veces');
  }

  testWidgets(
    'correcto: manda lo del contrato y muestra número y plazo del servidor',
    (t) async {
      servidor.respuestas.add((201, _hecho));
      await abrir(t);
      await completar(t);
      await escribir(t, 1, '1.240,50');
      await enviar(t);
      final p = servidor.pedidos.single;
      expect(p.headers['Idempotency-Key'], isNotEmpty);
      expect(
        p.data.toString(),
        allOf(
          contains('COMISION'),
          contains('BILLETERA'),
          contains('1240.50'),
          contains('BOB'),
          contains('APP'),
        ),
      );
      expect(find.text('REC-2026-000123'), findsOneWidget);
      // 03:00 UTC del 29 es 28 en La Paz: el plazo es el de la persona.
      expect(find.text('28 dic 2026 (5 días hábiles)'), findsOneWidget);
      expect(find.text(TextosDelReclamo.segundaInstancia), findsOneWidget);
    },
  );

  testWidgets(
    'límite: sin importe no viaja la moneda; un 503 conserva todo y repite la clave',
    (t) async {
      servidor.respuestas.addAll([(503, _error('AP-GW-503')), (201, _hecho)]);
      await abrir(t);
      await completar(t);
      await enviar(t);
      expect(find.textContaining('no está disponible'), findsOneWidget);
      expect(find.text('crudo'), findsNothing);
      expect(find.text('Me descontaron dos veces'), findsOneWidget);
      await enviar(t);
      final claves = servidor.pedidos
          .map((p) => p.headers['Idempotency-Key'])
          .toSet();
      expect(claves, hasLength(1));
      expect(servidor.pedidos.last.data.toString(), isNot(contains('BOB')));
      expect(find.text('REC-2026-000123'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: lo que falta se señala, y un importe mal escrito no se manda',
    (t) async {
      await abrir(t);
      await enviar(t);
      expect(find.text(TextosDelReclamo.faltaMotivo), findsOneWidget);
      expect(find.text(TextosDelReclamo.faltaProducto), findsOneWidget);
      expect(find.text(TextosDelReclamo.faltaDescripcion), findsOneWidget);
      await completar(t);
      await escribir(t, 1, '1,2,3');
      await enviar(t);
      expect(find.text('Escribí un monto como 1.240,50'), findsOneWidget);
      expect(servidor.pedidos, isEmpty);
    },
  );

  testWidgets(
    'desde un movimiento: el detalle ofrece ayuda y a la URL va solo el id',
    (t) async {
      Uri? destino;
      final ruteo = GoRouter(
        routes: [
          GoRoute(
            path: '/',
            builder: (_, _) => Scaffold(
              body: FilaDeMovimiento(
                movimiento: MovimientoBilletera(
                  id: idMovimiento,
                  sentido: MovimientoBilleteraSentidoEnum.DEBITO,
                  monto: Dinero(monto: '-25.00', moneda: DineroMonedaEnum.BOB),
                  saldoDisponiblePosterior: Dinero(
                    monto: '1.00',
                    moneda: DineroMonedaEnum.BOB,
                  ),
                  saldoRetenidoPosterior: Dinero(
                    monto: '0.00',
                    moneda: DineroMonedaEnum.BOB,
                  ),
                  glosa: 'Aporte del grupo',
                  registradoEn: DateTime.utc(2026, 10, 13, 14),
                ),
              ),
            ),
          ),
          GoRoute(
            path: '/soporte/tickets/nuevo',
            builder: (_, s) {
              destino = s.uri;
              return const Scaffold();
            },
          ),
        ],
      );
      await t.pumpWidget(
        MaterialApp.router(
          routerConfig: ruteo,
          theme: temaDesde(Tokens.claro, Brightness.light),
        ),
      );
      await t.tap(find.text('Aporte del grupo'));
      await t.pumpAndSettle();
      expect(find.text('\u2212Bs 25,00'), findsOneWidget);
      expect(find.text('13 oct 2026, 10:00 (La Paz)'), findsOneWidget);
      await t.tap(find.text('Pedir ayuda con este movimiento'));
      await t.pumpAndSettle();
      expect(destino!.queryParameters, {
        'referenciaTipo': 'MOVIMIENTO',
        'referenciaId': idMovimiento,
      });
    },
  );
}
