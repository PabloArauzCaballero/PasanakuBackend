import 'dart:convert';

import 'package:aportaya_movil/pantallas/alianzas/compra_protegida.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/compra_en_duda.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/confirmacion_de_compra.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H6.S1.M11 · la respuesta se corta DESPUÉS de comprar, la persona sale de la app y vuelve.
///
/// DOBLE con memoria de `POST /publicidad/compras`: la misma clave con otra confirmación devuelve
/// la compra original (#977, d6e7bb5c2); con otro contenido, 409 AP-CU00-01. [cuentaLaEvidencia]
/// es el servidor anterior, que comparaba también la confirmación.
class _Servidor {
  _Servidor({this.cuentaLaEvidencia = false});
  final bool cuentaLaEvidencia;
  String estado = 'RETENIDA';
  bool cortar = false;
  bool sinLista = false;

  /// Cuántas veces contesta «se está procesando» antes de devolverla.
  int enProceso = 0;
  List<Map<String, dynamic>> sucursales = const [];
  final claves = <String>[];
  final compras = <String, ({String pedido, Map<String, dynamic> compra})>{};

  void montar(Dio dio) {
    responderSegun(
      dio,
      '/publicidad/catalogo/${idDe(1)}',
      (_) => (200, publicacion(1)),
    );
    responderSegun(
      dio,
      '/publicidad/socios/$socioA/sucursales',
      (_) => (200, {'items': sucursales}),
    );
    responderSegun(
      dio,
      '/billetera/cuentas/propia',
      (_) =>
          (200, {'cuentaId': idDe(0xc01), 'moneda': 'BOB', 'estado': 'ACTIVA'}),
    );
    responderSegun(
      dio,
      '/billetera/compras/destino',
      metodo: 'POST',
      (_) => (200, {'destinoDeConfirmacion': idDe(0xd01)}),
    );
    responderSegun(
      dio,
      '/publicidad/compras/mias',
      (_) => sinLista
          ? (503, rechazo('AP-GW-503'))
          : (
              200,
              {
                'items': [for (final c in compras.values) c.compra],
                'proximoCursor': null,
              },
            ),
    );
    dio.interceptors.insert(
      0,
      InterceptorsWrapper(
        onRequest: (o, h) {
          if (o.path != '/publicidad/compras' || o.method != 'POST') {
            return h.next(o);
          }
          final clave = o.headers['Idempotency-Key'] as String;
          claves.add(clave);
          final cuerpo = Map<String, dynamic>.of(
            o.data as Map<String, dynamic>,
          );
          if (!cuentaLaEvidencia) cuerpo.remove('evidenciaMfa');
          final pedido = jsonEncode(cuerpo);
          final hecha = compras.putIfAbsent(
            clave,
            () => (
              pedido: pedido,
              compra: miCompra(1, estado: estado, puedeCalificar: false),
            ),
          );
          if (cortar) {
            cortar = false;
            return h.reject(
              DioException.connectionError(requestOptions: o, reason: 'corte'),
              true,
            );
          }
          if (enProceso > 0) {
            enProceso--;
            return h.reject(
              DioException.badResponse(
                statusCode: 409,
                requestOptions: o,
                response: Response(
                  requestOptions: o,
                  statusCode: 409,
                  data: rechazo('AP-CU00-02'),
                ),
              ),
              true,
            );
          }
          if (hecha.pedido != pedido) {
            return h.reject(
              DioException.badResponse(
                statusCode: 409,
                requestOptions: o,
                response: Response(
                  requestOptions: o,
                  statusCode: 409,
                  data: rechazo('AP-CU00-01'),
                ),
              ),
              true,
            );
          }
          h.resolve(
            Response<Map<String, dynamic>>(
              requestOptions: o,
              statusCode: 201,
              data: {
                'compraId': hecha.compra['compraId'],
                'publicacionId': idDe(1),
                'estado': hecha.compra['estado'],
                'monto': hecha.compra['monto'],
              },
            ),
            true,
          );
        },
      ),
    );
  }
}

void main() {
  late AlmacenEnMemoria almacen;
  late Sesion sesion;
  var evidencias = 0;
  var pasaron = Duration.zero;

  setUp(() async {
    almacen = AlmacenEnMemoria();
    evidencias = 0;
    pasaron = Duration.zero;
    String parte(Object o) =>
        base64Url.encode(utf8.encode(jsonEncode(o))).replaceAll('=', '');
    sesion = Sesion(AlmacenEnMemoria(), DateTime.now);
    await sesion.abrir(
      acceso: '${parte({'alg': 'none'})}.${parte({'sub': 'persona-1'})}.x',
    );
  });
  tearDown(() => sesion.dispose());

  /// Abre la app desde cero en [ruta], con lo que quedó en el teléfono.
  Future<void> abrir(
    WidgetTester t,
    _Servidor servidor, {
    String? ruta,
    double letra = 1,
    Size tamano = const Size(412, 2400),
  }) async {
    final dio = dobleDeLaTienda().dio;
    servidor.montar(dio);
    await t.pumpWidget(const SizedBox());
    await montarTienda(
      t,
      dio,
      inicial: ruta ?? '/alianzas/tienda/${idDe(1)}',
      letra: letra,
      tamano: tamano,
      almacen: almacen,
      sesionAbierta: sesion,
      extra: <Override>[
        comprasEnDudaProvider.overrideWithValue(
          ComprasEnDuda(
            almacen,
            sesion.usuarioId,
            () => DateTime.now().add(pasaron),
          ),
        ),
        confirmacionDeCompraProvider.overrideWithValue(
          (_, _, _) async => 'evidencia-${++evidencias}',
        ),
      ],
    );
    await asentar(t);
  }

  Future<void> comprar(WidgetTester t) async {
    await t.tap(find.byKey(const ValueKey('tienda-comprar')));
    await asentar(t);
    final boton = find.text('Comprar por Bs 85,00');
    await t.ensureVisible(boton);
    await t.tap(boton);
    await asentar(t);
  }

  testWidgets('correcto: al volver recupera ESA compra y no hace otra', (
    t,
  ) async {
    final servidor = _Servidor()..cortar = true;
    await abrir(t, servidor);
    await comprar(t);
    expect(
      find.textContaining('no sabemos si la compra se hizo'),
      findsOneWidget,
    );
    await abrir(t, servidor);
    await comprar(t);
    expect(find.text('Plata apartada'), findsOneWidget);
    expect(servidor.claves.toSet(), hasLength(1));
    expect(servidor.compras, hasLength(1));
    expect(evidencias, 2, reason: 'volvió a confirmar');
    expect(await almacen.leer('compra.en-duda.${idDe(1)}'), isNull);
  });

  testWidgets(
    'límite: con el servidor anterior insistir repite la clave; otra compra, solo tras verlas',
    (t) async {
      final servidor = _Servidor(cuentaLaEvidencia: true)..cortar = true;
      await abrir(t, servidor);
      await comprar(t);
      await abrir(t, servidor);
      await comprar(t);
      expect(find.textContaining('puede estar hecha'), findsOneWidget);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(servidor.claves.toSet(), hasLength(1));
      expect(servidor.compras, hasLength(1));

      pasaron = const Duration(minutes: 2);
      await t.tap(find.byKey(const ValueKey('compra-ver-mis-compras')));
      await asentar(t);
      expect(find.text('Compra sintética 1'), findsOneWidget);
      await abrir(t, servidor);
      await comprar(t);
      expect(
        servidor.compras,
        hasLength(2),
        reason: 'ya vio la primera: esta la quiso',
      );
    },
  );

  testWidgets(
    'límite: con otra sucursal, un doble toque en «Comprar» no la hace; tiene su botón',
    (t) async {
      final servidor = _Servidor()..cortar = true;
      await abrir(t, servidor);
      await comprar(t);
      servidor.sucursales = [sucursal(1)];
      await abrir(t, servidor);
      await t.tap(find.byKey(const ValueKey('tienda-comprar')));
      await asentar(t);
      for (var i = 0; i < 3; i++) {
        await t.tap(find.text('Comprar por Bs 85,00'));
        await t.pump(const Duration(milliseconds: 60));
      }
      await asentar(t);
      expect(find.textContaining('Hace poco intentaste'), findsOneWidget);
      expect(servidor.compras, hasLength(1));
      expect(evidencias, 1, reason: 'ni siquiera pide confirmar');
      await t.tap(find.byKey(const ValueKey('compra-hacer-otra')));
      await asentar(t);
      expect(servidor.compras, hasLength(2));
    },
  );

  testWidgets('correcto: si se está procesando espera y la termina sola', (
    t,
  ) async {
    final servidor = _Servidor()..enProceso = 2;
    await abrir(t, servidor);
    await t.tap(find.byKey(const ValueKey('tienda-comprar')));
    await asentar(t);
    await t.tap(find.text('Comprar por Bs 85,00'));
    await t.pump(const Duration(seconds: 1));
    await t.pump(const Duration(milliseconds: 300));
    expect(find.byKey(const ValueKey('compra-terminando')), findsOneWidget);
    expect(find.byKey(const ValueKey('compra-error')), findsNothing);
    for (var i = 0; i < 12; i++) {
      await t.pump(const Duration(seconds: 1));
    }
    await asentar(t);
    expect(find.text('Plata apartada'), findsOneWidget);
    expect(servidor.claves, hasLength(3));
    expect(servidor.claves.toSet(), hasLength(1));
    expect(evidencias, 1);
  });

  testWidgets(
    'límite: si no termina en algo más de un minuto, lo dice y guarda la clave',
    (t) async {
      final servidor = _Servidor()..enProceso = 1000;
      await abrir(t, servidor);
      await t.tap(find.byKey(const ValueKey('tienda-comprar')));
      await asentar(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      for (var i = 0; i < 90; i++) {
        await t.pump(const Duration(seconds: 1));
      }
      expect(find.textContaining('todavía se está terminando'), findsOneWidget);
      expect(servidor.claves, hasLength(16));
      servidor.enProceso = 0;
      await t.tap(find.text('Comprar por Bs 85,00'));
      await asentar(t);
      expect(servidor.claves.toSet(), hasLength(1));
      expect(find.text('Plata apartada'), findsOneWidget);
    },
  );

  testWidgets(
    'límite: verlas enseguida no suelta la clave: el pedido puede estar viajando',
    (t) async {
      final servidor = _Servidor(cuentaLaEvidencia: true)..cortar = true;
      await abrir(t, servidor);
      await comprar(t);
      await abrir(t, servidor);
      await comprar(t);
      await t.tap(find.byKey(const ValueKey('compra-ver-mis-compras')));
      await asentar(t);
      await abrir(t, servidor);
      await comprar(t);
      expect(servidor.claves.toSet(), hasLength(1));
      expect(servidor.compras, hasLength(1));
    },
  );

  testWidgets(
    'inválido: salir de la hoja mientras espera no rompe y guarda la clave',
    (t) async {
      final servidor = _Servidor()..enProceso = 1000;
      await abrir(t, servidor);
      await t.tap(find.byKey(const ValueKey('tienda-comprar')));
      await asentar(t);
      await t.tap(find.text('Comprar por Bs 85,00'));
      await t.pump(const Duration(seconds: 2));
      GoRouter.of(
        t.element(find.byKey(const ValueKey('compra-terminando'))),
      ).go('/pasanaku/mi-estado');
      for (var i = 0; i < 12; i++) {
        await t.pump(const Duration(seconds: 1));
      }
      expect(t.takeException(), isNull);
      expect(find.text('mis grupos'), findsOneWidget);
      expect(servidor.claves.length, lessThanOrEqualTo(2));
      expect(await almacen.leer('compra.en-duda.${idDe(1)}'), isNotNull);
    },
  );

  testWidgets('inválido: si «Mis compras» no carga, la clave no se suelta', (
    t,
  ) async {
    final servidor = _Servidor(cuentaLaEvidencia: true)..cortar = true;
    await abrir(t, servidor);
    await comprar(t);
    await abrir(t, servidor);
    await comprar(t);
    servidor.sinLista = true;
    pasaron = const Duration(minutes: 2);
    await t.tap(find.byKey(const ValueKey('compra-ver-mis-compras')));
    await asentar(t);
    await abrir(t, servidor);
    await comprar(t);
    expect(servidor.claves.toSet(), hasLength(1));
  });

  testWidgets(
    'límite: una que no terminó se retoma desde su seguimiento con la misma clave',
    (t) async {
      final servidor = _Servidor()
        ..estado = 'PENDIENTE_RETENCION'
        ..cortar = true;
      await abrir(t, servidor);
      await comprar(t);
      final seguimiento = '/alianzas/tienda/mis-compras/${idDe(0x901)}';
      await abrir(t, servidor, ruta: seguimiento);
      expect(find.text('Sin terminar'), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('compra-retomar')));
      await asentar(t);
      await comprar(t);
      expect(servidor.claves, hasLength(2));
      expect(servidor.claves.toSet(), hasLength(1));

      almacen = AlmacenEnMemoria();
      await abrir(t, servidor, ruta: seguimiento);
      expect(
        find.byKey(const ValueKey('compra-retomar')),
        findsNothing,
        reason: 'sin la clave sería otra compra',
      );
    },
  );

  testWidgets(
    'límite: 360x640 y letra al doble, con el aviso se llega a los tres botones',
    (t) async {
      final servidor = _Servidor(cuentaLaEvidencia: true)..cortar = true;
      await abrir(t, servidor);
      await comprar(t);
      await abrir(t, servidor, letra: 2, tamano: const Size(360, 640));
      await comprar(t);
      for (final boton in [
        find.byKey(const ValueKey('compra-ver-mis-compras')),
        find.text('Comprar por Bs 85,00'),
        find.text('Cancelar'),
      ]) {
        await t.ensureVisible(boton);
        await t.pump();
        expect(boton.hitTestable(), findsOneWidget);
      }
      expect(t.takeException(), isNull);
    },
  );

  for (final (letra, alto) in [(1.0, 800.0), (2.0, 640.0)]) {
    testWidgets(
      'el aviso de duda va antes del detalle y se ve desde su comienzo (letra $letra)',
      (t) async {
        final servidor = _Servidor(cuentaLaEvidencia: true)..cortar = true;
        await abrir(t, servidor);
        await comprar(t);
        await abrir(t, servidor, letra: letra, tamano: Size(360, alto));
        await comprar(t);
        final aviso = find.byKey(const ValueKey('compra-error'));
        final hoja = find.ancestor(
          of: aviso,
          matching: find.byType(Scrollable),
        );
        expect(
          t.getTopLeft(aviso).dy,
          greaterThanOrEqualTo(t.getTopLeft(hoja.first).dy),
        );
        expect(
          t.getBottomLeft(aviso).dy,
          lessThan(
            t.getTopLeft(find.byType(RetencionEnBreve, skipOffstage: false)).dy,
          ),
        );
        if (letra == 1) {
          expect(
            find.byKey(const ValueKey('compra-ver-mis-compras')).hitTestable(),
            findsOneWidget,
          );
        }
      },
    );
  }
}
