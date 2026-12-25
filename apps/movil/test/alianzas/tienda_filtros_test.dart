import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_movil/pantallas/alianzas/dominio/errores_de_la_tienda.dart';
import 'package:aportaya_movil/pantallas/alianzas/pie_del_catalogo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H1.S5.M2 y H1.S5.M3 · buscador (300 ms), carrusel, filtros y tarjeta, contra el DOBLE del
/// contrato 1.3.0 (ver doble_de_la_tienda.dart). Tres niveles: correcto, límite e inválido.
void main() {
  testWidgets(
    'correcto: el carrusel sale ordenado y elegir una categoría la manda',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      final xAlmacen = t.getTopLeft(find.text('Almacén y abarrotes').first).dx;
      final xTecno = t.getTopLeft(find.text('Tecnología')).dx;
      expect(xAlmacen, lessThan(xTecno), reason: 'por `orden`, no por llegada');
      await t.tap(find.byKey(const ValueKey('categoria-ALMACEN')));
      await asentar(t);
      expect(consultasDelCatalogo(pedidos).last['categoria'], 'ALMACEN');
    },
  );

  testWidgets('correcto: el buscador espera 300 ms y manda q; antes no pide', (
    t,
  ) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    adaptador.onGet(
      '/publicidad/categorias',
      (s) => s.reply(200, categorias()),
    );
    adaptador.onGet(
      '/publicidad/catalogo',
      (s) => s.reply(200, pagina([publicacion(1)])),
    );
    await montarTienda(t, dio);
    await asentar(t);
    final antes = consultasDelCatalogo(pedidos).length;
    await t.enterText(find.byType(TextField).first, 'cafe');
    await t.pump(const Duration(milliseconds: 299));
    expect(
      consultasDelCatalogo(pedidos).length,
      antes,
      reason: 'a los 299 ms no pidió',
    );
    await t.pump(const Duration(milliseconds: 1));
    await asentar(t);
    expect(consultasDelCatalogo(pedidos).last['q'], 'cafe');
  });

  testWidgets(
    'límite: con una sola letra no se manda q (AP-CU140-04 no llega a pasar)',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      await t.enterText(find.byType(TextField).first, 'c');
      await t.pump(const Duration(milliseconds: 400));
      await asentar(t);
      expect(
        consultasDelCatalogo(pedidos).every((q) => !q.containsKey('q')),
        isTrue,
      );
    },
  );

  testWidgets(
    'correcto: la hoja de filtros manda precio, entrega, calificación y orden',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('tienda-abrir-filtros')));
      await asentar(t);
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-min')),
          matching: find.byType(TextField),
        ),
        '5',
      );
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-max')),
          matching: find.byType(TextField),
        ),
        '10,5',
      );
      await t.tap(find.text('Hasta 3 días'));
      await t.tap(find.text('4 o más estrellas'));
      await t.tap(find.text('Menor precio'));
      await t.pump();
      await t.tap(find.text('Ver resultados'));
      await asentar(t);
      final q = consultasDelCatalogo(pedidos).last;
      expect(q['precioMin'], '5.00');
      expect(q['precioMax'], '10.50');
      expect(q['entregaMaxDias'], 3);
      expect(q['calificacionMin'], 4);
      expect(q['orden'], 'PRECIO_ASC');
      expect(find.text('Filtros (4)'), findsOneWidget);
      // Quitar un chip quita solo ese filtro.
      await t.ensureVisible(find.byTooltip('Quitar Menor precio'));
      await t.tap(find.byTooltip('Quitar Menor precio'));
      await asentar(t);
      expect(consultasDelCatalogo(pedidos).last.containsKey('orden'), isFalse);
      expect(consultasDelCatalogo(pedidos).last['precioMin'], '5.00');
    },
  );

  testWidgets(
    'inválido: mínimo mayor que el máximo se marca en el campo y no se pide',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      final antes = consultasDelCatalogo(pedidos).length;
      await t.tap(find.byKey(const ValueKey('tienda-abrir-filtros')));
      await asentar(t);
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-min')),
          matching: find.byType(TextField),
        ),
        '10',
      );
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-max')),
          matching: find.byType(TextField),
        ),
        '5',
      );
      await t.tap(find.text('Ver resultados'));
      await asentar(t);
      expect(
        find.text('El mínimo no puede ser mayor que el máximo.'),
        findsOneWidget,
      );
      expect(
        find.text('Ver resultados'),
        findsOneWidget,
        reason: 'la hoja sigue abierta con lo escrito',
      );
      expect(consultasDelCatalogo(pedidos).length, antes);
    },
  );

  testWidgets(
    'inválido (R0-618 H1): un precio de 25 cifras se marca en el campo, no lanza y no se pide',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      final antes = consultasDelCatalogo(pedidos).length;
      await t.tap(find.byKey(const ValueKey('tienda-abrir-filtros')));
      await asentar(t);
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-min')),
          matching: find.byType(TextField),
        ),
        '1234567890123456789012345',
      );
      await t.tap(find.text('Ver resultados'));
      await asentar(t);
      expect(t.takeException(), isNull);
      expect(
        find.text('El importe puede tener hasta 12 cifras antes de la coma.'),
        findsOneWidget,
      );
      expect(find.text('Ver resultados'), findsOneWidget);
      expect(consultasDelCatalogo(pedidos).length, antes);
    },
  );

  testWidgets(
    'inválido (R0-618 H2): mínimo de 17 cifras y máximo 1 no viaja; el error queda en el campo',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('tienda-abrir-filtros')));
      await asentar(t);
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-min')),
          matching: find.byType(TextField),
        ),
        '99999999999999999',
      );
      await t.enterText(
        find.descendant(
          of: find.byKey(const ValueKey('filtro-precio-max')),
          matching: find.byType(TextField),
        ),
        '1',
      );
      await t.tap(find.text('Ver resultados'));
      await asentar(t);
      expect(t.takeException(), isNull);
      expect(
        consultasDelCatalogo(pedidos).any((q) => q.containsKey('precioMin')),
        isFalse,
      );
      expect(find.text('Ver resultados'), findsOneWidget);
    },
  );

  testWidgets('límite: la tienda sin ofertas no ofrece buscar ni filtrar', (
    t,
  ) async {
    final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
    adaptador.onGet(
      '/publicidad/categorias',
      (s) => s.reply(200, categorias()),
    );
    adaptador.onGet('/publicidad/catalogo', (s) => s.reply(200, pagina([])));
    await montarTienda(t, dio);
    await asentar(t);
    expect(find.text('Todavía no hay ofertas de aliados'), findsOneWidget);
    expect(find.byType(TextField), findsNothing);
    expect(find.byKey(const ValueKey('tienda-abrir-filtros')), findsNothing);
  });

  testWidgets(
    'límite: nada coincide → dice qué hacer y «Quitar filtros» vuelve a todo',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      adaptador.onGet('/publicidad/catalogo', (s) => s.reply(200, pagina([])));
      await t.enterText(find.byType(TextField).first, 'yerba');
      await t.pump(const Duration(milliseconds: 300));
      await asentar(t);
      expect(
        find.text('No encontramos ofertas con esos filtros'),
        findsOneWidget,
      );
      expect(
        find.byType(TextField),
        findsOneWidget,
        reason: 'el buscador sigue para corregir',
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await t.tap(find.byKey(const ValueKey('tienda-quitar-filtros')));
      await asentar(t);
      expect(consultasDelCatalogo(pedidos).last.containsKey('q'), isFalse);
      expect(find.text('Café de altura sintético'), findsOneWidget);
      expect(
        find.text('yerba'),
        findsNothing,
        reason: 'el buscador queda vacío',
      );
    },
  );

  testWidgets(
    'inválido: 501 con filtros → «todavía no disponible» y «Ver toda la tienda»',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await montarTienda(t, dio);
      await asentar(t);
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(501, rechazo('AP-INT-501')),
      );
      await t.tap(find.byKey(const ValueKey('categoria-HOGAR')));
      await asentar(t);
      expect(find.text(mensajeNoDisponible), findsOneWidget);
      expect(find.textContaining('texto crudo'), findsNothing);
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(200, pagina([publicacion(1)])),
      );
      await t.tap(find.byKey(const ValueKey('tienda-ver-toda')));
      await asentar(t);
      expect(
        consultasDelCatalogo(pedidos).last.containsKey('categoria'),
        isFalse,
      );
      expect(find.text('Café de altura sintético'), findsOneWidget);
    },
  );

  testWidgets(
    'inválido: 400 AP-CU140-03 se explica sin el código ni el texto del backend',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(400, rechazo('AP-CU140-03')),
      );
      await montarTienda(t, dio);
      await asentar(t);
      expect(find.byType(EstadoError), findsOneWidget);
      expect(
        find.text('Esa categoría ya no está en la tienda. Elegí otra.'),
        findsOneWidget,
      );
      expect(find.textContaining('texto crudo'), findsNothing);
    },
  );

  testWidgets(
    'inválido: sin red → error de conexión con reintento; las categorías no tapan la tienda',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(500, rechazo('AP-INT-01')),
      );
      adaptador.onGet('/publicidad/catalogo', (s) => s.throws(0, caidaDeRed()));
      await montarTienda(t, dio);
      await asentar(t);
      expect(find.byType(EstadoError), findsOneWidget);
      expect(find.textContaining('No hay conexión'), findsOneWidget);
      expect(
        find.text(
          'No pudimos traer las categorías. Podés buscar igual o probar de nuevo.',
        ),
        findsOneWidget,
      );
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      await t.tap(find.byKey(const ValueKey('tienda-categorias-reintentar')));
      await asentar(t);
      expect(find.text('Tecnología'), findsOneWidget);
    },
  );

  testWidgets(
    'correcto: la tarjeta es un solo toque que se lee entero y abre la ficha',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      final asa = t.ensureSemantics();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(
          200,
          pagina([publicacion(1, monto: '1250.00', guardada: false)]),
        ),
      );
      adaptador.onGet(
        '/publicidad/catalogo/${idDe(1)}',
        (s) => s.reply(200, publicacion(1, monto: '1250.00')),
      );
      final r = await montarTienda(t, dio);
      await asentar(t);
      expect(
        find.bySemanticsLabel(
          RegExp('Precio.*1.250,00.*\nCafé de altura sintético\nComercio'),
        ),
        findsOneWidget,
      );
      await expectLater(t, meetsGuideline(androidTapTargetGuideline));
      await expectLater(t, meetsGuideline(labeledTapTargetGuideline));
      await t.tap(find.byKey(ValueKey('publicacion-${idDe(1)}')));
      await asentar(t);
      expect(r.state.uri.toString(), '/alianzas/tienda/${idDe(1)}');
      asa.dispose();
    },
  );

  testWidgets(
    'límite: 50 ítems en tres páginas por cursor opaco, sin repetir',
    (t) async {
      final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      final cursores = <Object?>[];
      responderSegun(dio, '/publicidad/catalogo', (o) {
        final cursor = o.queryParameters['cursor'] as String?;
        cursores.add(cursor);
        final desde = cursor == null ? 0 : int.parse(cursor.split('-').last);
        final hasta = (desde + 20).clamp(0, 50);
        return (
          200,
          pagina([
            for (var i = desde; i < hasta; i++)
              publicacion(i + 1, titulo: 'Oferta ${i + 1}'),
          ], cursor: hasta < 50 ? 'cursor-$hasta' : null),
        );
      });
      await montarTienda(t, dio, tamano: const Size(412, 30000));
      await asentar(t);
      for (var i = 1; i <= 50; i++) {
        expect(
          find.text('Oferta $i'),
          findsOneWidget,
          reason: 'sin repetir ni perder: $i',
        );
      }
      expect(cursores, [null, 'cursor-20', 'cursor-40']);
    },
  );

  testWidgets(
    'límite: una página toda repetida no corta la lista; un cursor que se repite la termina',
    (t) async {
      final (:dio, :adaptador, pedidos: _) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/categorias',
        (s) => s.reply(200, categorias()),
      );
      final cursores = <Object?>[];
      responderSegun(dio, '/publicidad/catalogo', (o) {
        final c = o.queryParameters['cursor'];
        cursores.add(c);
        return (
          200,
          switch (c) {
            null => pagina([publicacion(1, titulo: 'Una')], cursor: 'a'),
            'a' => pagina([publicacion(1, titulo: 'Una')], cursor: 'b'),
            _ => pagina([publicacion(2, titulo: 'Dos')], cursor: 'b'),
          },
        );
      });
      await montarTienda(t, dio);
      await asentar(t);
      expect(find.text('Una'), findsOneWidget);
      expect(find.text('Dos'), findsOneWidget);
      expect(cursores, [null, 'a', 'b']);
      expect(find.byType(PieDelCatalogo), findsNothing);
    },
  );
}
