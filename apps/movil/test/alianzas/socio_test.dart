import 'package:aportaya_diseno/atomos/esqueleto.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H1.S5.M4 · la página del socio contra el DOBLE del contrato 1.3.0 (`verPerfilDeSocio`,
/// `listarCatalogoDelSocio`). Cuatro estados del perfil y del catálogo, 404 sin contar por
/// qué, y «Sugerir» solo con una compra entregada de ese socio.
const _ruta = '/alianzas/tienda/socios/$socioA';

void _misCompras(dynamic adaptador, List<Map<String, dynamic>> items) =>
    adaptador.onGet(
      '/publicidad/compras/mias',
      (s) => s.reply(200, {'items': items, 'proximoCursor': null}),
    );

Future<void> _opiniones(WidgetTester t) async {
  await t.tap(find.text('Opiniones'));
  await asentar(t);
}

void main() {
  testWidgets('cargando: esqueleto mientras llega el perfil', (t) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    adaptador.onGet(
      '/publicidad/socios/$socioA',
      (s) => s.reply(200, perfil(), delay: const Duration(seconds: 1)),
    );
    adaptador.onGet(
      '/publicidad/socios/$socioA/catalogo',
      (s) => s.reply(200, pagina([])),
    );
    _misCompras(adaptador, []);
    await montarTienda(t, dio, inicial: _ruta);
    await t.pump(const Duration(milliseconds: 100));
    expect(find.byType(Esqueleto), findsWidgets);
    await t.pump(const Duration(seconds: 2));
    await asentar(t);
    expect(find.text('Comercio sintético Uno'), findsWidgets);
  });

  testWidgets(
    'con datos: cabecera, estadísticas, reparto y sus ofertas; nada de contacto',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      final asa = t.ensureSemantics();
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(200, perfil()),
      );
      adaptador.onGet(
        '/publicidad/socios/$socioA/catalogo',
        (s) => s.reply(
          200,
          pagina([publicacion(1), publicacion(2, titulo: 'Yerba sintética')]),
        ),
      );
      _misCompras(adaptador, []);
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(find.text('Comercio sintético Uno'), findsWidgets);
      expect(find.text('Negocio verificado'), findsOneWidget);
      expect(find.text('Almacén y abarrotes'), findsOneWidget);
      expect(find.text('7 ventas entregadas'), findsOneWidget);
      expect(find.text('Yerba sintética'), findsOneWidget);
      expect(find.text('Enviar mensaje'), findsOneWidget);
      await _opiniones(t);
      expect(find.bySemanticsLabel('Ventas entregadas: 7'), findsOneWidget);
      expect(
        find.bySemanticsLabel('Entrega promedio: 2,5 días'),
        findsOneWidget,
      );
      expect(find.bySemanticsLabel('Ofertas a la venta: 2'), findsOneWidget);
      expect(
        find.bySemanticsLabel(RegExp('Calificación 4,0 de 5, 5 reseñas')),
        findsNWidgets(2),
        reason: 'en la cabecera y en Opiniones',
      );
      expect(find.bySemanticsLabel('4 estrellas: 3 reseñas'), findsOneWidget);
      expect(
        find.text('Sugerirle algo'),
        findsNothing,
        reason: 'sin compra entregada',
      );
      expect(find.textContaining('@'), findsNothing);
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(textContrastGuideline));
      asa.dispose();
    },
  );

  testWidgets(
    'límite: sin reseñas ni entregas dice «sin datos», sin barras; sin ofertas orienta',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(200, perfil(promedio: null, cantidad: 0, entrega: null)),
      );
      adaptador.onGet(
        '/publicidad/socios/$socioA/catalogo',
        (s) => s.reply(200, pagina([])),
      );
      _misCompras(adaptador, []);
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(find.text('Este comercio no tiene ofertas ahora'), findsOneWidget);
      await _opiniones(t);
      expect(find.text('Sin reseñas todavía'), findsNWidgets(2));
      expect(find.byType(LinearProgressIndicator), findsNothing);
      expect(
        find.bySemanticsLabel('Entrega promedio: Sin datos todavía'),
        findsOneWidget,
      );
    },
  );

  for (final (caso, compras, aparece) in [
    (
      'RETENIDA no cuenta y la entregada es de otro socio',
      [
        miCompra(1, estado: 'RETENIDA', puedeCalificar: false),
        miCompra(2, socio: socioB),
      ],
      false,
    ),
    (
      'una ENTREGA_CONFIRMADA de este socio',
      [miCompra(3, estado: 'ENTREGA_CONFIRMADA')],
      true,
    ),
  ]) {
    testWidgets(
      'límite: «Sugerirle algo» con $caso → ${aparece ? 'aparece' : 'no aparece'}',
      (t) async {
        final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
        adaptador.onGet(
          '/publicidad/socios/$socioA',
          (s) => s.reply(200, perfil()),
        );
        adaptador.onGet(
          '/publicidad/socios/$socioA/catalogo',
          (s) => s.reply(200, pagina([])),
        );
        _misCompras(adaptador, compras);
        await montarTienda(t, dio, inicial: _ruta);
        await asentar(t);
        expect(
          find.text('Sugerirle algo'),
          aparece ? findsOneWidget : findsNothing,
        );
      },
    );
  }

  testWidgets(
    'inválido: 404 dice que no está, igual para todo motivo, y vuelve a la tienda',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(404, rechazo('AP-NADA-01')),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      _misCompras(adaptador, []);
      final r = await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(find.text('Este comercio no está en la tienda'), findsOneWidget);
      expect(find.textContaining('texto crudo'), findsNothing);
      await t.tap(find.byKey(const ValueKey('socio-volver')));
      await asentar(t);
      expect(r.state.uri.toString(), '/alianzas/tienda');
    },
  );

  testWidgets(
    'inválido: 500 del perfil → error accionable; reintentar lo trae',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(500, rechazo('AP-INT-01')),
      );
      adaptador.onGet(
        '/publicidad/socios/$socioA/catalogo',
        (s) => s.reply(200, pagina([])),
      );
      _misCompras(adaptador, []);
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(find.byType(EstadoError), findsOneWidget);
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(200, perfil()),
      );
      await t.tap(find.text('Volver a intentar'));
      await asentar(t);
      expect(find.text('7 ventas entregadas'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: 501 del catálogo del socio (L1 sin desplegar) → «todavía no disponible»',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/socios/$socioA',
        (s) => s.reply(200, perfil()),
      );
      adaptador.onGet(
        '/publicidad/socios/$socioA/catalogo',
        (s) => s.reply(501, rechazo('AP-INT-501')),
      );
      _misCompras(adaptador, []);
      await montarTienda(t, dio, inicial: _ruta);
      await asentar(t);
      expect(find.textContaining('todavía no está disponible'), findsOneWidget);
      expect(find.text('Volver a intentar'), findsOneWidget);
    },
  );
}
