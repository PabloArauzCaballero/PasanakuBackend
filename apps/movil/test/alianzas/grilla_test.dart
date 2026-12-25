import 'package:aportaya_movil/pantallas/alianzas/foto_de_la_oferta.dart';
import 'package:aportaya_movil/pantallas/alianzas/grilla_de_publicaciones.dart';
import 'package:aportaya_movil/pantallas/alianzas/tarjeta_de_publicacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'doble_de_la_tienda.dart';

/// H1.S1 · la grilla: columnas por ancho y letra, foto cuadrada, precio primero, perezosa.
void main() {
  test(
    'columnas: 2 en teléfono, 3 desde 600, 4 desde 840; letra grande, la mitad',
    () {
      expect([320.0, 599.0, 600.0, 839.0, 840.0, 1280.0].map(columnasPara), [
        2,
        2,
        3,
        3,
        4,
        4,
      ]);
      expect(
        [320.0, 600.0, 840.0].map((a) => columnasPara(a, textoGrande: true)),
        [1, 1, 2],
      );
    },
  );

  Future<void> tienda(
    WidgetTester t, {
    required Size tamano,
    int cuantas = 6,
    double letra = 1,
    Map<String, dynamic>? cerca,
  }) async {
    final (:dio, :adaptador, pedidos: _) = dobleDeLaTienda();
    adaptador
      ..onGet('/publicidad/categorias', (s) => s.reply(200, categorias()))
      ..onGet(
        '/publicidad/catalogo',
        (s) => s.reply(
          200,
          pagina([
            for (var i = 1; i <= cuantas; i++)
              publicacion(i, titulo: 'Oferta $i', cercania: cerca),
          ]),
        ),
      );
    await montarTienda(t, dio, tamano: tamano, letra: letra);
    await asentar(t);
  }

  testWidgets(
    'correcto: a 360 hay dos fotos cuadradas lado a lado y el precio va antes del título',
    (t) async {
      await tienda(t, tamano: const Size(360, 800), cerca: cercania(3));
      final uno = t.getRect(find.byKey(ValueKey('publicacion-${idDe(1)}')));
      final dos = t.getRect(find.byKey(ValueKey('publicacion-${idDe(2)}')));
      expect(dos.top, uno.top);
      expect(dos.left, greaterThan(uno.right));
      final foto = t.getSize(find.byType(FotoDeLaOferta).first);
      expect(foto.width, closeTo(foto.height, 0.01));
      expect(
        t.getRect(find.byType(FotoDeLaOferta).first).bottom,
        lessThan(560),
        reason: 'la primera fila de fotos se ve entera sin desplazar',
      );
      expect(
        t.getTopLeft(find.text('Bs 85,00').first).dy,
        lessThan(t.getTopLeft(find.text('Oferta 1')).dy),
      );
      expect(find.text('a 3 km · La Paz'), findsWidgets);
    },
  );

  testWidgets(
    'límite: 320 con la letra al doble pasa a una columna, sin desborde',
    (t) async {
      await tienda(t, tamano: const Size(320, 2400), letra: 2);
      final uno = t.getRect(find.byKey(ValueKey('publicacion-${idDe(1)}')));
      final dos = t.getRect(find.byKey(ValueKey('publicacion-${idDe(2)}')));
      expect(dos.left, uno.left);
      expect(dos.top, greaterThan(uno.bottom));
      expect(t.takeException(), isNull);
    },
  );

  testWidgets('límite: con 200 ofertas arma solo las que se ven', (t) async {
    await tienda(t, tamano: const Size(360, 800), cuantas: 200);
    expect(
      t.widgetList(find.byType(TarjetaDePublicacion)).length,
      lessThan(20),
    );
    expect(find.text('Oferta 200'), findsNothing);
  });

  testWidgets('el buscador se va al bajar y vuelve apenas se sube', (t) async {
    await tienda(t, tamano: const Size(360, 800), cuantas: 40);
    final buscador = find.byKey(const ValueKey('tienda-buscar'));
    await t.drag(find.byType(CustomScrollView), const Offset(0, -900));
    await asentar(t);
    expect(buscador.hitTestable(), findsNothing);
    await t.drag(find.byType(CustomScrollView), const Offset(0, 200));
    await asentar(t);
    expect(buscador.hitTestable(), findsOneWidget);
  });
}
