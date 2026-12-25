import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H1.S5.M5 (lista) · «Mis compras» contra el DOBLE de `listarMisCompras` 1.3.0. Cuatro
/// estados y la regla de la casa: sin compra entregada el botón «Calificar» no aparece.
const _ruta = '/alianzas/tienda/mis-compras';

void main() {
  testWidgets('cargando: esqueleto mientras llegan las compras', (t) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    adaptador.onGet(
      '/publicidad/compras/mias',
      (s) => s.reply(200, {
        'items': [],
        'proximoCursor': null,
      }, delay: const Duration(seconds: 1)),
    );
    await montarTienda(t, dio, inicial: _ruta);
    await t.pump(const Duration(milliseconds: 100));
    expect(find.byType(Esqueleto), findsOneWidget);
    await t.pump(const Duration(seconds: 2));
    await asentar(t);
  });

  testWidgets(
    'con datos: «Calificar» solo en la entregada sin reseña; el estado se lee en texto',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/compras/mias',
        (s) => s.reply(200, {
          'items': [
            miCompra(1, estado: 'PAGADA'),
            miCompra(2, estado: 'RETENIDA', puedeCalificar: false),
            miCompra(
              3,
              estado: 'ENTREGA_CONFIRMADA',
              puedeCalificar: false,
              resenaId: idDe(0x701),
            ),
            // El servidor dice «puede» pero la compra NO está entregada: la app no ofrece calificar.
            miCompra(4, estado: 'LIBERADA', puedeCalificar: true),
          ],
          'proximoCursor': null,
        }),
      );
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(
        find.byKey(ValueKey('compra-calificar-${idDe(0x901)}')),
        findsOneWidget,
      );
      expect(
        find.byKey(ValueKey('compra-calificar-${idDe(0x902)}')),
        findsNothing,
      );
      expect(
        find.byKey(ValueKey('compra-calificar-${idDe(0x903)}')),
        findsNothing,
      );
      expect(
        find.byKey(ValueKey('compra-calificar-${idDe(0x904)}')),
        findsNothing,
      );
      expect(find.text('Entregada y pagada'), findsOneWidget);
      expect(find.text('Esperando la entrega'), findsOneWidget);
      expect(
        find.text('Vas a poder calificarla cuando el comercio la entregue.'),
        findsNWidgets(2),
      );
      expect(find.text('Ya la calificaste. ¡Gracias!'), findsOneWidget);
      expect(find.text('Bs 120,50'), findsNWidgets(4));
    },
  );

  testWidgets('límite: vacío orienta y lleva a la tienda', (t) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    adaptador.onGet(
      '/publicidad/compras/mias',
      (s) => s.reply(200, {'items': [], 'proximoCursor': null}),
    );
    adaptador.onGet(
      '/publicidad/categorias',
      (s) => s.reply(200, categorias()),
    );
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(200, pagina([publicacion(1)])),
    );
    final r = await montarTienda(t, dio, inicial: _ruta);
    await asentar(t);
    expect(find.text('Todavía no compraste en la tienda'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('mis-compras-ir-a-la-tienda')));
    await asentar(t);
    expect(r.state.uri.toString(), '/alianzas/tienda');
  });

  testWidgets(
    'límite: «Ver más compras» pide con el cursor y suma sin borrar',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/compras/mias',
        (s) => s.reply(200, {
          'items': [miCompra(1)],
          'proximoCursor': 'c-1',
        }),
      );
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      adaptador.onGet(
        '/publicidad/compras/mias',
        (s) => s.reply(200, {
          'items': [miCompra(2)],
          'proximoCursor': null,
        }),
      );
      await t.tap(find.text('Ver más compras'));
      await asentar(t);
      expect(find.text('Compra sintética 1'), findsOneWidget);
      expect(find.text('Compra sintética 2'), findsOneWidget);
      expect(
        pedidos
            .where((p) => p.path == '/publicidad/compras/mias')
            .last
            .queryParameters['cursor'],
        'c-1',
      );
    },
  );

  testWidgets(
    'inválido: 501 (L2 sin desplegar) → «todavía no disponible» con reintento',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/compras/mias',
        (s) => s.reply(501, rechazo('AP-INT-501')),
      );
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(find.byType(EstadoError), findsOneWidget);
      expect(find.textContaining('todavía no está disponible'), findsOneWidget);
    },
  );

  testWidgets('inválido: sin red → error de conexión, no un vacío', (t) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    adaptador.onGet(
      '/publicidad/compras/mias',
      (s) => s.throws(0, caidaDeRed()),
    );
    await montarTienda(t, dio, inicial: _ruta);
    await asentar(t);
    expect(find.textContaining('No hay conexión'), findsOneWidget);
    expect(find.text('Todavía no compraste en la tienda'), findsNothing);
  });
}
