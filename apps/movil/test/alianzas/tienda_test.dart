import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/pantallas/alianzas/pantalla_publicacion.dart';
import 'package:aportaya_movil/pantallas/alianzas/pantalla_tienda.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// CORR-C H4 · la tienda de aliados contra el contrato `listarCatalogoDeAliados` /
/// `verPublicacionDeAliado` (publicidad 1.1.0). El servidor es un DOBLE del contrato con la
/// forma real del JSON; aliados, productos y precios son SINTÉTICOS. Cuatro estados
/// (cargando, con datos, vacío, error), sin permiso, el detalle, el 404 y la paginación.
const _p1 = 'c47a0000-0000-4000-8000-0000000000d1';
const _p2 = 'c47a0000-0000-4000-8000-0000000000d2';
const _p3 = 'c47a0000-0000-4000-8000-0000000000d3';

Map<String, dynamic> _pub(
  String id,
  String titulo,
  String monto, {
  String? img,
}) => {
  'publicacionId': id,
  'aliado': {
    'socioId': 'c47a0000-0000-4000-8000-0000000000a1',
    'nombre': 'Aliado de demostración 1',
  },
  'titulo': titulo,
  'descripcion': 'Producto sintético de demostración.',
  'imagenUrl': img,
  'precio': {'monto': monto, 'moneda': 'BOB'},
  'entregaEstimadaDias': 2,
  'publicadaDesde': '2026-12-03T12:00:00Z',
  'vigenteHasta': null,
};

Map<String, dynamic> _pagina(
  List<Map<String, dynamic>> items, {
  String? proximoId,
}) => {
  'items': items,
  'proximoFecha': proximoId == null ? null : '2026-12-03T12:00:00Z',
  'proximoId': proximoId,
};

Future<GoRouter> _montar(WidgetTester t, Dio dio) async {
  final sesion = await sesionActivaDePrueba();
  addTearDown(sesion.dispose);
  t.view.physicalSize = const Size(412, 1600);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final enrutador = GoRouter(
    initialLocation: '/alianzas/tienda',
    routes: [
      GoRoute(
        path: '/alianzas/tienda',
        builder: (c, s) => const PantallaTienda(),
        routes: [
          GoRoute(
            path: ':id',
            builder: (c, s) =>
                PantallaPublicacion(publicacionId: s.pathParameters['id']!),
          ),
        ],
      ),
      GoRoute(
        path: '/pasanaku/mi-estado',
        builder: (c, s) => const Scaffold(body: Text('mis grupos')),
      ),
    ],
  );
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        sesionProvider.overrideWithValue(sesion),
      ],
      child: MaterialApp.router(
        theme: temaDesde(Tokens.claro, Brightness.light),
        routerConfig: enrutador,
      ),
    ),
  );
  return enrutador;
}

void main() {
  testWidgets('cargando: esqueleto mientras llega el catálogo', (t) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(200, _pagina([]), delay: const Duration(seconds: 1)),
    );
    await _montar(t, dio);
    await t.pump(const Duration(milliseconds: 100));
    expect(find.byType(Esqueleto), findsOneWidget);
    await t.pump(const Duration(seconds: 2)); // el doble responde al segundo
    await asentar(t);
    expect(find.byType(Esqueleto), findsNothing);
  });

  testWidgets(
    'con datos: cada oferta con su aliado, su precio en Bs y la entrega',
    (t) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(
          200,
          _pagina([
            _pub(_p1, 'Canasta', '1250.00'),
            _pub(_p2, 'Ollas', '40.00'),
          ]),
        ),
      );
      await _montar(t, dio);
      await asentar(t);
      expect(find.text('Canasta'), findsOneWidget);
      expect(find.text('Bs 1.250,00'), findsOneWidget);
      expect(find.text('Bs 40,00'), findsOneWidget);
      expect(find.text('De Aliado de demostración 1'), findsNWidgets(2));
      expect(find.text('Entrega estimada: 2 días'), findsNWidgets(2));
      expect(
        find.text('Ver más ofertas'),
        findsNothing,
        reason: 'sin cursor no hay más',
      );
    },
  );

  testWidgets('vacío: orienta y lleva a mis grupos', (t) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet('/publicidad/catalogo', (s) => s.reply(200, _pagina([])));
    await _montar(t, dio);
    await asentar(t);
    expect(find.text('Todavía no hay ofertas de aliados'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('tienda-ir-a-mis-grupos')));
    await asentar(t);
    expect(find.text('mis grupos'), findsOneWidget);
  });

  testWidgets('error: 500 → error accionable; reintentar vuelve a pedir', (
    t,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(500, {'codigo': 'AP-INT-01', 'trazaId': 't'}),
    );
    await _montar(t, dio);
    await asentar(t);
    expect(find.byType(EstadoError), findsOneWidget);
    expect(
      find.textContaining('AP-INT-01'),
      findsNothing,
      reason: 'nunca el código crudo como mensaje',
    );
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(200, _pagina([_pub(_p1, 'Canasta', '85.00')])),
    );
    await t.tap(
      find.descendant(
        of: find.byType(EstadoError),
        matching: find.text('Volver a intentar'),
      ),
    );
    await asentar(t);
    expect(find.text('Canasta'), findsOneWidget);
  });

  testWidgets('sin permiso: 403 → error accionable, sin ofertas', (t) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(403, {'codigo': 'AP-SEG-01', 'trazaId': 't'}),
    );
    await _montar(t, dio);
    await asentar(t);
    expect(find.byType(EstadoError), findsOneWidget);
    expect(find.text('Canasta'), findsNothing);
  });

  testWidgets(
    'inválido: un precio fuera del contrato no se dibuja; se ve el error',
    (t) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, _pagina([_pub(_p1, 'Canasta', '85.5')])),
      );
      await _montar(t, dio);
      await asentar(t);
      expect(t.takeException(), isNull);
      expect(find.byType(EstadoError), findsOneWidget);
      expect(find.text('Canasta'), findsNothing);
    },
  );

  testWidgets(
    'límite: «Ver más» suma la página siguiente; si falla, lo ya cargado queda',
    (t) async {
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(
          200,
          _pagina([_pub(_p1, 'Canasta', '85.00')], proximoId: _p1),
        ),
      );
      await _montar(t, dio);
      await asentar(t);
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(500, {'codigo': 'AP-INT-01', 'trazaId': 't'}),
      );
      await t.tap(find.byKey(const ValueKey('tienda-ver-mas')));
      await asentar(t);
      expect(find.text('Canasta'), findsOneWidget);
      expect(
        find.text(
          'No pudimos traer más ofertas. Probá de nuevo en un momento.',
        ),
        findsOneWidget,
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, _pagina([_pub(_p3, 'Auriculares', '320.00')])),
      );
      await t.tap(find.byKey(const ValueKey('tienda-ver-mas')));
      await asentar(t);
      expect(find.text('Canasta'), findsOneWidget);
      expect(find.text('Auriculares'), findsOneWidget);
      expect(find.text('Ver más ofertas'), findsNothing);
    },
  );

  testWidgets(
    'detalle: precio, aliado, imagen de respaldo y «Comprar con mi saldo» habilitado',
    (t) async {
      final semantica = t.ensureSemantics();
      final (:dio, :adaptador) = dioSimulado();
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, _pagina([_pub(_p1, 'Canasta', '85.00')])),
      );
      adaptador.onGet(
        '/publicidad/catalogo/$_p1',
        (s) => s.reply(
          200,
          _pub(
            _p1,
            'Canasta',
            '85.00',
            img: 'https://imagenes.ejemplo.invalid/d1.png',
          ),
        ),
      );
      final enrutador = await _montar(t, dio);
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('publicacion-$_p1')));
      await asentar(t);
      expect(enrutador.state.uri.path, '/alianzas/tienda/$_p1');
      expect(find.text('Bs 85,00'), findsOneWidget);
      expect(find.bySemanticsLabel('Imagen de la oferta'), findsOneWidget);
      final comprar = t.widget<Boton>(
        find.byKey(const ValueKey('tienda-comprar')),
      );
      // CORR-C H5: la compra con saldo ya existe (CU-139); su flujo lo prueba compra_test.dart.
      expect(comprar.onPressed, isNotNull);
      expect(comprar.motivoDeBloqueo, isNull);
      semantica.dispose();
    },
  );

  testWidgets('detalle 404: «ya no está disponible» y vuelve a la tienda', (
    t,
  ) async {
    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet('/publicidad/catalogo', (s) => s.reply(200, _pagina([])));
    adaptador.onGet('/publicidad/catalogo/$_p2', (s) => s.reply(404, null));
    final enrutador = await _montar(t, dio);
    await asentar(t);
    enrutador.push('/alianzas/tienda/$_p2');
    await asentar(t);
    expect(find.text('Esta oferta ya no está disponible'), findsOneWidget);
    await t.tap(find.text('Volver a la tienda'));
    await asentar(t);
    expect(enrutador.state.uri.path, '/alianzas/tienda');
  });
}
