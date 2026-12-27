import 'dart:convert';

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/dominio/error_de_red.dart';
import 'package:aportaya_movil/dominio/operacion_a_confirmar.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/confirmacion_de_compra.dart';
import 'package:aportaya_movil/pantallas/alianzas/fila_de_sucursal.dart';
import 'package:aportaya_movil/pantallas/alianzas/pantalla_publicacion.dart';
import 'package:aportaya_movil/pantallas/alianzas/textos_de_la_tienda.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import 'doble_de_la_tienda.dart';

/// CORR-C H5.S1.M4 · «Comprar con mi saldo» con hoja de confirmación (CU-139) contra el
/// contrato `comprarAAliado` (publicidad 1.2.0). El servidor es un DOBLE del contrato con la
/// forma real del JSON; la oferta y el aliado son SINTÉTICOS. Doble envío bloqueado, éxito,
/// error accionable (422 y 503, sin perder la hoja) y billetera sin activar.
const _pub = 'c47a0000-0000-4000-8000-0000000000e1';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _compra = 'c47a0000-0000-4000-8000-0000000000f1';

Map<String, dynamic> _oferta() => {
  'publicacionId': _pub,
  'aliado': {
    'socioId': 'c47a0000-0000-4000-8000-0000000000a1',
    'nombre': 'Aliado de demostración 1',
  },
  'titulo': 'Canasta',
  'descripcion': 'Producto sintético de demostración.',
  'imagenUrl': null,
  'precio': {'monto': '85.00', 'moneda': 'BOB'},
  'entregaEstimadaDias': 2,
  'publicadaDesde': '2026-12-03T12:00:00Z',
  'vigenteHasta': null,
};

Map<String, dynamic> _salida() => {
  'compraId': _compra,
  'publicacionId': _pub,
  'estado': 'RETENIDA',
  'monto': {'monto': '85.00', 'moneda': 'BOB'},
  'venceEn': '2026-12-11T12:00:00Z',
};

/// Cuenta los POST a la compra y guarda la última clave de idempotencia.
class _Contador extends Interceptor {
  int compras = 0;
  final claves = <String?>[];
  Map<String, dynamic>? cuerpo;
  @override
  void onRequest(RequestOptions o, RequestInterceptorHandler h) {
    if (o.method == 'POST' && o.path.endsWith('/publicidad/compras')) {
      compras++;
      claves.add(o.headers['Idempotency-Key'] as String?);
      final d = o.data;
      cuerpo = d is Map
          ? Map<String, dynamic>.from(d)
          : d is String
          ? Map<String, dynamic>.from(jsonDecode(d) as Map)
          : null;
    }
    h.next(o);
  }
}

Future<_Contador> _montar(
  WidgetTester t,
  ({Dio dio, DioAdapter adaptador}) simulado, {
  bool conCuenta = true,
  List<Map<String, dynamic>> sucursales = const [],
  PedirConfirmacion? confirmar,
  int estadoDeSucursales = 200,
  AlmacenEnMemoria? almacen,
  String? token,
  bool conLaHojaReal = false,
}) async {
  final (:dio, :adaptador) = simulado;
  adaptador.onGet('/publicidad/catalogo/$_pub', (s) => s.reply(200, _oferta()));
  adaptador.onGet(
    '/publicidad/socios/$socioA/sucursales',
    (s) => s.reply(estadoDeSucursales, {'items': sucursales}),
  );
  adaptador.onGet(
    '/billetera/cuentas/propia',
    (s) => conCuenta
        ? s.reply(200, {
            'cuentaId': _cuenta,
            'moneda': 'BOB',
            'estado': 'ACTIVA',
          })
        : s.reply(422, {
            'codigo': 'AP-CU13-01',
            'mensaje': 'sin billetera',
            'trazaId': 't',
          }),
    queryParameters: {'moneda': 'BOB'},
  );
  responderSegun(
    dio,
    '/billetera/compras/destino',
    metodo: 'POST',
    (o) => (200, {'destinoDeConfirmacion': 'destino-sintetico'}),
  );
  final contador = _Contador();
  dio.interceptors.insert(0, contador);
  final sesion = await sesionActivaDePrueba();
  if (token != null) await sesion.abrir(acceso: token);
  addTearDown(sesion.dispose);
  t.view.physicalSize = const Size(412, 1600);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final enrutador = GoRouter(
    routes: [
      GoRoute(
        path: '/',
        builder: (_, _) => const PantallaPublicacion(publicacionId: _pub),
      ),
      GoRoute(
        path: '/alianzas/tienda/mis-compras/:id',
        builder: (_, s) => Scaffold(body: Text('destino:${s.uri.path}')),
      ),
    ],
  );
  addTearDown(enrutador.dispose);
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(almacen ?? AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        sesionProvider.overrideWithValue(sesion),
        if (!conLaHojaReal)
          confirmacionDeCompraProvider.overrideWithValue(
            confirmar ?? (_, _, _) async => 'evidencia-sintetica',
          ),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  await asentar(t);
  return contador;
}

Future<void> _abrirHoja(WidgetTester t) async {
  await t.tap(find.byKey(const ValueKey('tienda-comprar')));
  await asentar(t);
  expect(find.text('Confirmá tu compra'), findsOneWidget);
  expect(
    find.textContaining('Apartamos Bs 85,00 de tu saldo'),
    findsOneWidget,
    reason: 'dice qué pasa con la plata antes de comprar',
  );
  expect(find.textContaining('Si en 7 días no hubo entrega'), findsWidgets);
}

void main() {
  testWidgets(
    'doble envío bloqueado: dos toques en «Comprar» mandan UNA compra',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida(), delay: const Duration(seconds: 1)),
        data: Matchers.any,
      );
      final contador = await _montar(t, simulado);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await t.pump(const Duration(milliseconds: 50));
      await t.tap(find.text('Comprar por Bs 85,00'), warnIfMissed: false);
      await t.pump(const Duration(milliseconds: 50));
      expect(contador.compras, 1);
      await t.pump(const Duration(seconds: 2));
      await asentar(t);
      expect(contador.compras, 1);
      expect(
        find.text('destino:/alianzas/tienda/mis-compras/$_compra'),
        findsOneWidget,
        reason: 'la compra hecha lleva a su seguimiento',
      );
      expect(contador.cuerpo?.containsKey('sucursalId'), isFalse);
      expect(contador.cuerpo?['cuentaBilleteraId'], _cuenta);
      expect(contador.cuerpo?['montoEsperado'], {
        'monto': '85.00',
        'moneda': 'BOB',
      });
      expect(contador.claves.single, isNotEmpty);
    },
  );

  testWidgets(
    '422 AP-CU139-04: dice qué pasó y qué hacer, y la hoja sigue abierta',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(422, {
          'codigo': 'AP-CU139-04',
          'mensaje': 'crudo del servidor',
          'trazaId': 't',
        }),
        data: Matchers.any,
      );
      await _montar(t, simulado);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(
        find.text(
          'No te alcanza el saldo disponible. Recargá tu billetera y volvé a intentar.',
        ),
        findsOneWidget,
      );
      expect(find.text('crudo del servidor'), findsNothing);
      expect(find.text('Confirmá tu compra'), findsOneWidget);
    },
  );

  testWidgets(
    '503: el reintento reusa la MISMA clave (no se cobra dos veces)',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(503, {
          'codigo': 'AP-CU139-09',
          'mensaje': 'x',
          'trazaId': 't',
        }),
        data: Matchers.any,
      );
      final contador = await _montar(t, simulado);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(find.byKey(const ValueKey('compra-error')), findsOneWidget);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.compras, 2);
      expect(contador.claves[0], contador.claves[1]);
    },
  );

  testWidgets('sin billetera activa: lo dice y no manda la compra', (t) async {
    final simulado = dioSimulado();
    final contador = await _montar(t, simulado, conCuenta: false);
    await _abrirHoja(t);
    await t.tap(find.text('Comprar por Bs 85,00'));
    await asentar(t);
    expect(
      find.text('Para comprar con saldo, tu billetera tiene que estar activa.'),
      findsOneWidget,
    );
    expect(contador.compras, 0);
  });

  testWidgets(
    'sucursales · correcto: con una sola, la compra va con ella sin preguntar',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida()),
        data: Matchers.any,
      );
      final contador = await _montar(t, simulado, sucursales: [sucursal(1)]);
      await _abrirHoja(t);
      expect(find.text('¿Dónde lo retirás?'), findsNothing);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.cuerpo?['sucursalId'], idDe(0xa01));
    },
  );

  testWidgets(
    'sucursales · límite: con varias hay que elegir; no compra hasta que se elige',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida()),
        data: Matchers.any,
      );
      final contador = await _montar(
        t,
        simulado,
        sucursales: [
          sucursal(1),
          sucursal(2, nombre: 'Sucursal Sur'),
        ],
      );
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.compras, 0);
      expect(find.text('Elegí en qué sucursal lo retirás.'), findsOneWidget);
      await t.tap(
        find.descendant(
          of: find.byKey(const ValueKey('compra-confirmar')),
          matching: find.text('Sucursal Sur'),
        ),
      );
      await asentar(t);
      expect(find.text('Elegí en qué sucursal lo retirás.'), findsNothing);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.cuerpo?['sucursalId'], idDe(0xa02));
    },
  );

  for (final escala in [1.0, 1.3]) {
    testWidgets(
      'sucursales · límite: en 360×640 con letra ×$escala, el botón fijo no tapa el aviso',
      (t) async {
        final contador = await _montar(
          t,
          dioSimulado(),
          sucursales: [for (var n = 1; n <= 3; n++) sucursal(n)],
        );
        t.view.physicalSize = const Size(360, 640);
        t.platformDispatcher.textScaleFactorTestValue = escala;
        addTearDown(t.platformDispatcher.clearTextScaleFactorTestValue);
        await _abrirHoja(t);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await t.pumpAndSettle();
        expect(contador.compras, 0);
        expect(
          find.text('Elegí en qué sucursal lo retirás.').hitTestable(),
          findsOneWidget,
        );
      },
    );
  }

  testWidgets(
    'sucursales · inválido: AP-CU139-11 se explica y la hoja sigue abierta',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(422, rechazo('AP-CU139-11')),
        data: Matchers.any,
      );
      await _montar(t, simulado, sucursales: [sucursal(1)]);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(find.textContaining('Esa sucursal ya no entrega'), findsOneWidget);
      expect(find.textContaining('texto crudo'), findsNothing);
    },
  );

  group('segunda confirmación (doble del componente común)', () {
    void responder(({Dio dio, DioAdapter adaptador}) d, List<int> estados) {
      responderSegun(
        d.dio,
        '/publicidad/compras',
        metodo: 'POST',
        (_) => switch (estados.removeAt(0)) {
          201 => (201, _salida()),
          422 => (422, rechazo('AP-CU13-13')),
          final e => (e, rechazo('AP-CU139-09')),
        },
      );
    }

    testWidgets(
      'correcto: se ata a cuenta, destino, importe y a la MISMA clave de la compra',
      (t) async {
        final d = dioSimulado();
        responder(d, [201]);
        final pedidas = <OperacionAConfirmar>[];
        final contador = await _montar(
          t,
          d,
          confirmar: (_, l, aQuien) async {
            expect(aQuien, 'Aliado de demostración 1');
            pedidas.add(l);
            return 'evidencia-1';
          },
        );
        await _abrirHoja(t);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        final l = pedidas.single;
        expect(
          (l.cuentaBilleteraId, l.instrumentoDestinoId, l.monto, l.moneda),
          (_cuenta, 'destino-sintetico', '85.00', 'BOB'),
        );
        expect(contador.claves.single, l.claveIdempotencia);
        expect(contador.cuerpo?['evidenciaMfa'], 'evidencia-1');
      },
    );

    testWidgets(
      'límite: si se arrepiente no compra y sigue elegida la sucursal',
      (t) async {
        final contador = await _montar(
          t,
          dioSimulado(),
          sucursales: [
            sucursal(1),
            sucursal(2, nombre: 'Sucursal Sur'),
          ],
          confirmar: (_, _, _) async => null,
        );
        await _abrirHoja(t);
        await t.tap(
          find.descendant(
            of: find.byKey(const ValueKey('compra-confirmar')),
            matching: find.text('Sucursal Sur'),
          ),
        );
        await asentar(t);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        expect(contador.compras, 0);
        expect(find.byKey(const ValueKey('compra-error')), findsNothing);
        final marcada = t.widget<FilaDeSucursal>(
          find.byWidgetPredicate(
            (w) =>
                w is FilaDeSucursal &&
                !w.conHorario &&
                w.sucursal.nombre == 'Sucursal Sur',
          ),
        );
        expect(marcada.elegida, isTrue);
      },
    );

    testWidgets(
      'límite: tras un corte reintenta con la misma clave y evidencia, sin pedirla otra vez',
      (t) async {
        final d = dioSimulado();
        responder(d, [503, 201]);
        var veces = 0;
        final contador = await _montar(
          t,
          d,
          confirmar: (_, _, _) async => 'evidencia-${++veces}',
        );
        await _abrirHoja(t);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        expect(veces, 1);
        expect(contador.compras, 2);
        expect(contador.claves.toSet(), hasLength(1));
      },
    );

    testWidgets(
      'inválido: AP-CU13-13 lo dice; el próximo intento pide otra confirmación con otra clave',
      (t) async {
        final d = dioSimulado();
        responder(d, [422, 201]);
        var veces = 0;
        final contador = await _montar(
          t,
          d,
          confirmar: (_, _, _) async => 'evidencia-${++veces}',
        );
        await _abrirHoja(t);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        expect(
          find.textContaining('No se apartó nada de tu saldo'),
          findsOneWidget,
        );
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        expect(veces, 2);
        expect(contador.claves.toSet(), hasLength(2));
        expect(contador.cuerpo?['evidenciaMfa'], 'evidencia-2');
      },
    );
  });

  for (final (cuando, titulo, ofreceVerlas) in [
    ('antes de mandarla', TextosDeLaTienda.compraNoMandada, false),
    ('después de mandarla', TextosDeLaTienda.compraSinRespuesta, true),
  ]) {
    testWidgets('sin conexión $cuando: lo dice y '
        '${ofreceVerlas ? 'ofrece' : 'no ofrece'} «Mis compras»', (t) async {
      final d = dioSimulado();
      final corte = DioException(
        requestOptions: RequestOptions(path: '/publicidad/compras'),
        type: DioExceptionType.connectionError,
        error: ErrorDeRed(),
      );
      d.dio.interceptors.add(
        InterceptorsWrapper(
          onRequest: (o, h) => ofreceVerlas && o.path == '/publicidad/compras'
              ? h.reject(corte)
              : h.next(o),
        ),
      );
      final contador = await _montar(
        t,
        d,
        confirmar: (_, _, _) async => ofreceVerlas ? 'evidencia' : throw corte,
      );
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.compras, ofreceVerlas ? 1 : 0);
      expect(find.text(titulo), findsOneWidget);
      expect(find.textContaining('lo último que vimos'), findsNothing);
      expect(
        find.byKey(const ValueKey('compra-ver-mis-compras')),
        ofreceVerlas ? findsOneWidget : findsNothing,
      );
    });
  }

  /// Repetir una clave devuelve la compra anterior con 201, en el estado que esté (R2, P1).
  Future<_Contador> comprarCon(WidgetTester t, String estado) async {
    final simulado = dioSimulado();
    simulado.adaptador.onPost(
      '/publicidad/compras',
      (s) => s.reply(201, {..._salida(), 'estado': estado}),
      data: Matchers.any,
    );
    final contador = await _montar(t, simulado);
    await _abrirHoja(t);
    await t.tap(find.text('Comprar por Bs 85,00'));
    await asentar(t);
    return contador;
  }

  final seguimiento = find.text(
    'destino:/alianzas/tienda/mis-compras/$_compra',
  );

  for (final (estado, aviso) in [
    ('RETENIDA', 'Compra hecha'),
    ('PENDIENTE_RETENCION', 'Estamos procesando tu compra'),
    ('ENTREGA_CONFIRMADA', 'Ya habías hecho esta compra'),
    ('PAGADA', 'Ya habías hecho esta compra'),
    ('PAGO_FALLIDO', 'Ya habías hecho esta compra'),
  ]) {
    testWidgets('201 $estado: dice «$aviso» y abre su seguimiento', (t) async {
      await comprarCon(t, estado);
      expect(find.textContaining(aviso), findsOneWidget);
      if (estado != 'RETENIDA') {
        expect(find.textContaining('Compra hecha'), findsNothing);
      }
      expect(seguimiento, findsOneWidget);
      final claves = ProviderScope.containerOf(
        t.element(seguimiento),
      ).read(idempotenciaProvider);
      expect(
        claves.isNotEmpty,
        estado == 'PENDIENTE_RETENCION',
        reason: 'mientras se procesa, comprar de nuevo retoma la misma compra',
      );
    });
  }

  for (final (estado, mensaje) in [
    ('RECHAZADA', 'No se pudo hacer la compra y no se movió plata'),
    ('LIBERADA', 'Esa compra ya se cerró'),
  ]) {
    testWidgets(
      '201 $estado: no es una compra hecha; se explica y el toque siguiente es otro intento',
      (t) async {
        final contador = await comprarCon(t, estado);
        expect(find.textContaining('Compra hecha'), findsNothing);
        expect(seguimiento, findsNothing);
        expect(find.textContaining(mensaje), findsOneWidget);
        await t.tap(find.text('Comprar por Bs 85,00'));
        await asentar(t);
        expect(contador.claves.toSet(), hasLength(2));
      },
    );
  }

  testWidgets(
    'sucursales · inválido: si no cargaron, no compra; lo dice y al traerlas sí',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida()),
        data: Matchers.any,
      );
      final contador = await _montar(t, simulado, estadoDeSucursales: 500);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.compras, 0);
      expect(find.textContaining('Antes de comprar'), findsOneWidget);
      simulado.adaptador.onGet(
        '/publicidad/socios/$socioA/sucursales',
        (s) => s.reply(200, {
          'items': [sucursal(1)],
        }),
      );
      await t.tap(find.byKey(const ValueKey('sucursales-reintentar')).last);
      await asentar(t);
      expect(find.textContaining('Antes de comprar'), findsNothing);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.cuerpo?['sucursalId'], idDe(0xa01));
    },
  );

  testWidgets(
    'con otra compra del mismo producto en duda avisa; al insistir, compra',
    (t) async {
      final simulado = dioSimulado();
      simulado.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida()),
        data: Matchers.any,
      );
      String parte(Object o) =>
          base64Url.encode(utf8.encode(jsonEncode(o))).replaceAll('=', '');
      final almacen = AlmacenEnMemoria();
      await almacen.guardar(
        'compra.en-duda.$_pub',
        jsonEncode({
          'clave': idDe(0xf01),
          'contenido': '80.00|',
          'persona': 'persona-1',
          'desde': DateTime.now().toUtc().toIso8601String(),
        }),
      );
      final contador = await _montar(
        t,
        simulado,
        almacen: almacen,
        token: '${parte({'alg': 'none'})}.${parte({'sub': 'persona-1'})}.x',
      );
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(contador.compras, 0);
      expect(
        find.textContaining('no llegamos a saber si se hizo'),
        findsOneWidget,
      );
      await t.tap(find.byKey(const ValueKey('compra-hacer-otra')));
      await asentar(t);
      expect(contador.compras, 1);
      expect(contador.claves.single, isNot(idDe(0xf01)));
    },
  );

  group('segunda confirmación con la hoja común de la app', () {
    // La hoja de abajo muestra «cargando» mientras se confirma: nunca se queda quieta.
    Future<void> pasos(WidgetTester t) async {
      for (var i = 0; i < 12; i++) {
        await t.pump(const Duration(milliseconds: 100));
      }
    }

    Future<void> escribir(WidgetTester t) async {
      await t.enterText(
        find
            .descendant(
              of: find.byType(CampoOTP),
              matching: find.byType(TextField),
            )
            .first,
        '123456',
      );
      await pasos(t);
    }

    Future<_Contador> abrir(
      WidgetTester t, {
      List<String> rechazos = const [],
    }) async {
      final d = dioSimulado();
      conSegundoFactor(d.adaptador, rechazos: rechazos);
      d.adaptador.onPost(
        '/publicidad/compras',
        (s) => s.reply(201, _salida()),
        data: Matchers.any,
      );
      final contador = await _montar(t, d, conLaHojaReal: true);
      await _abrirHoja(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await pasos(t);
      expect(find.text('Confirmá esta compra'), findsOneWidget);
      expect(find.textContaining('Aliado de demostración 1'), findsWidgets);
      expect(contador.compras, 0, reason: 'sin confirmar no sale nada');
      return contador;
    }

    testWidgets('correcto: con el código, compra y manda la evidencia', (
      t,
    ) async {
      final contador = await abrir(t);
      await escribir(t);
      if (find.text('Confirmar y comprar').evaluate().isNotEmpty) {
        await t.tap(find.text('Confirmar y comprar'));
        await pasos(t);
      }
      expect(contador.compras, 1);
      expect(contador.cuerpo?['evidenciaMfa'], isNotEmpty);
    });

    testWidgets('límite: «Volver sin comprar» deja la hoja como estaba', (
      t,
    ) async {
      final contador = await abrir(t);
      await t.ensureVisible(find.text('Volver sin comprar'));
      await t.tap(find.text('Volver sin comprar'));
      await pasos(t);
      expect(contador.compras, 0);
      expect(find.text('Confirmá tu compra'), findsOneWidget);
      expect(find.byKey(const ValueKey('compra-error')), findsNothing);
    });

    testWidgets('inválido: con un código equivocado no se compra', (t) async {
      final contador = await abrir(t, rechazos: ['AP-CU04-04']);
      Future<void> confirmar() async {
        await escribir(t);
        if (find.text('Confirmar y comprar').evaluate().isNotEmpty) {
          await t.tap(find.text('Confirmar y comprar'));
          await pasos(t);
        }
      }

      await confirmar();
      expect(contador.compras, 0);
      expect(find.text('Confirmá esta compra'), findsOneWidget);
      expect(find.textContaining('texto crudo'), findsNothing);
      // De ahí se vuelve sin comprar y con lo elegido.
      await t.ensureVisible(find.text('Volver sin comprar'));
      await t.tap(find.text('Volver sin comprar'));
      await pasos(t);
      expect(contador.compras, 0);
      expect(find.text('Confirmá tu compra'), findsOneWidget);
    });
  });
}
