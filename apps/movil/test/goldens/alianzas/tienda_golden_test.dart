import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../alianzas/doble_de_la_tienda.dart';
import '../../comun.dart';
import '../cargar_fuentes_de_aplicacion.dart';

/// L3.S5.M1 · la tienda nueva en 360×800, 768×1024 y 1280×800, en claro y oscuro, con las
/// fuentes reales: tienda, página del socio, «Mis compras» y la hoja de calificar. Son
/// goldens de comparación (el job «App — goldens (Linux)» es el árbitro) y a la vez las
/// capturas de la prueba visual (regla 95.7), miradas una por una.
///
/// DOBLE declarado del contrato 1.3.0 con datos SINTÉTICOS (ver doble_de_la_tienda.dart). Los
/// íconos 3D de categoría no están (lote L4): se ve el respaldo, a propósito.
const _tamanos = {
  'movil': Size(360, 800),
  'tablet': Size(768, 1024),
  'escritorio': Size(1280, 800),
};

void _doble(dynamic adaptador) {
  adaptador.onGet('/publicidad/categorias', (s) => s.reply(200, categorias()));
  adaptador.onGet(
    '/publicidad/catalogo',
    (s) => s.reply(
      200,
      pagina([
        publicacion(1, guardada: false),
        publicacion(
          2,
          titulo: 'Yerba mate sintética de 1 kg',
          guardada: true,
          monto: '32.50',
          promedio: null,
          resenas: 0,
        ),
        publicacion(
          3,
          titulo: 'Licuadora sintética',
          categoria: 'HOGAR',
          monto: '1250.00',
          socio: socioB,
          promedio: '3.5',
          resenas: 4,
        ),
      ], cursor: 'c-3'),
    ),
  );
  adaptador.onGet('/publicidad/socios/$socioA', (s) => s.reply(200, perfil()));
  adaptador.onGet(
    '/publicidad/socios/$socioA/catalogo',
    (s) => s.reply(
      200,
      pagina([
        publicacion(1),
        publicacion(2, titulo: 'Yerba mate sintética de 1 kg'),
      ]),
    ),
  );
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
      ],
      'proximoCursor': null,
    }),
  );
}

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final MapEntry(key: equipo, value: tamano) in _tamanos.entries) {
    for (final (tema, brillo) in [
      ('claro', Brightness.light),
      ('oscuro', Brightness.dark),
    ]) {
      Future<void> montar(WidgetTester t, String ruta) async {
        t.platformDispatcher.accessibilityFeaturesTestValue =
            const FakeAccessibilityFeatures(disableAnimations: true);
        addTearDown(t.platformDispatcher.clearAccessibilityFeaturesTestValue);
        final (:dio, :adaptador, :pedidos) = dobleDeLaTienda();
        _doble(adaptador);
        await montarTienda(
          t,
          dio,
          inicial: ruta,
          tamano: tamano,
          brillo: brillo,
        );
        await asentar(t);
      }

      Future<void> foto(WidgetTester t, String pantalla) async {
        expect(
          t.takeException(),
          isNull,
          reason: '$pantalla: sin desborde ni error',
        );
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('imagenes/${pantalla}_${equipo}_$tema.png'),
        );
      }

      testWidgets('tienda · $equipo · $tema', (t) async {
        await montar(t, '/alianzas/tienda');
        await foto(t, 'tienda');
      });

      testWidgets('socio · $equipo · $tema', (t) async {
        await montar(t, '/alianzas/tienda/socios/$socioA');
        await foto(t, 'socio');
      });

      testWidgets('mis compras · $equipo · $tema', (t) async {
        await montar(t, '/alianzas/tienda/mis-compras');
        await foto(t, 'mis_compras');
      });

      testWidgets('calificar · $equipo · $tema', (t) async {
        await montar(t, '/alianzas/tienda/mis-compras');
        await t.tap(find.byKey(ValueKey('compra-calificar-${idDe(0x901)}')));
        await asentar(t);
        await t.tap(
          find.descendant(
            of: find.byKey(const ValueKey('calificar-producto')),
            matching: find.byTooltip('4 de 5'),
          ),
        );
        await t.tap(
          find.descendant(
            of: find.byKey(const ValueKey('calificar-socio')),
            matching: find.byTooltip('5 de 5'),
          ),
        );
        await t.enterText(
          find.descendant(
            of: find.byKey(const ValueKey('calificar-texto')),
            matching: find.byType(TextField),
          ),
          'Llegó en dos días y bien empacado.',
        );
        FocusManager.instance.primaryFocus?.unfocus();
        await asentar(t);
        await foto(t, 'calificar');
      });
    }
  }
}
