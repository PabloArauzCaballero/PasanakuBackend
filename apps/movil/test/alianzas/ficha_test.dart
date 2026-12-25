import 'package:aportaya_movil/pantallas/conversaciones/contenido/mapa_osm.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/envios.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/producto_del_hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../conversaciones/apoyo/api_falsa.dart';
import '../conversaciones/apoyo/dispositivo_falso.dart';
import '../conversaciones/apoyo/sinteticos.dart';
import 'doble_de_la_tienda.dart';

/// H2 y H3.S1.M1 · la ficha contra el DOBLE de publicidad 3.0.0: galería, vendedor, las dos
/// acciones siempre a la vista, sucursales en sus cuatro estados y el mensaje al comercio.
final _ruta = '/alianzas/tienda/${idDe(1)}';

void main() {
  late Dio dio;
  late DioAdapter adaptador;
  late ApiFalsa api;

  setUp(() {
    final d = dobleDeLaTienda();
    dio = d.dio;
    adaptador = d.adaptador;
    api = ApiFalsa();
  });

  void ficha({List<String>? fotos}) => adaptador.onGet(
    '/publicidad/catalogo/${idDe(1)}',
    (s) => s.reply(200, publicacion(1, fotos: fotos)),
  );
  void sucursales(List<Map<String, dynamic>> items, {int estado = 200}) =>
      adaptador.onGet(
        '/publicidad/socios/$socioA/sucursales',
        (s) => s.reply(
          estado,
          estado == 200 ? {'items': items} : rechazo('AP-INT-01'),
        ),
      );

  Future<void> montar(
    WidgetTester t, {
    Size tamano = const Size(360, 2400),
    double letra = 1,
    List<Override> extra = const [],
  }) async {
    await montarTienda(
      t,
      dio,
      inicial: _ruta,
      tamano: tamano,
      letra: letra,
      extra: [apiDeConversacionesProvider.overrideWithValue(api), ...extra],
    );
    await asentar(t);
  }

  group('galería', () {
    testWidgets(
      'correcto: se pasa con el dedo y con el botón; el contador y el lector dicen cuál',
      (t) async {
        final asa = t.ensureSemantics();
        ficha(fotos: ['/a', '/b', '/c']);
        sucursales([]);
        await montar(t);
        expect(find.text('1/3'), findsOneWidget);
        expect(find.byTooltip('Foto anterior'), findsNothing);
        await t.tap(find.byTooltip('Foto siguiente'));
        await t.pumpAndSettle();
        expect(find.text('2/3'), findsOneWidget);
        expect(
          find.bySemanticsLabel('Foto 2 de 3 de la oferta'),
          findsOneWidget,
        );
        await t.drag(
          find.byKey(const ValueKey('galeria')),
          const Offset(-300, 0),
        );
        await t.pumpAndSettle();
        expect(find.text('3/3'), findsOneWidget);
        expect(find.byTooltip('Foto siguiente'), findsNothing);
        asa.dispose();
      },
    );

    testWidgets('límite: con una foto no hay contador ni botones', (t) async {
      ficha(fotos: ['/a']);
      sucursales([]);
      await montar(t);
      expect(find.byKey(const ValueKey('galeria')), findsNothing);
      expect(find.byTooltip('Foto siguiente'), findsNothing);
    });
  });

  for (final (nombre, tamano, letra) in [
    ('360×640', const Size(360, 640), 1.0),
    ('320×568 con la letra al doble', const Size(320, 568), 2.0),
    ('1280×800', const Size(1280, 800), 1.0),
  ]) {
    testWidgets(
      '«Enviar mensaje» y «Comprar» a la vista sin desplazar: $nombre',
      (t) async {
        final asa = t.ensureSemantics();
        ficha(fotos: ['/a', '/b']);
        sucursales([sucursal(1), sucursal(2)]);
        await montar(t, tamano: tamano, letra: letra);
        for (final llave in ['ficha-mensaje', 'tienda-comprar']) {
          final boton = find.byKey(ValueKey(llave)).hitTestable();
          expect(boton, findsOneWidget, reason: llave);
          expect(t.getRect(boton).bottom, lessThanOrEqualTo(tamano.height));
        }
        // Con letra grande es un ícono: su nombre viaja como tooltip, que el lector dice.
        expect(
          letra > 1
              ? find.byTooltip('Enviar mensaje')
              : find.bySemanticsLabel('Enviar mensaje'),
          findsOneWidget,
        );
        expect(t.takeException(), isNull);
        await expectLater(t, meetsGuideline(androidTapTargetGuideline));
        asa.dispose();
      },
    );
  }

  testWidgets('el vendedor se presenta como verificado y lleva a su página', (
    t,
  ) async {
    ficha();
    sucursales([]);
    adaptador
      ..onGet('/publicidad/socios/$socioA', (s) => s.reply(200, perfil()))
      ..onGet(
        '/publicidad/socios/$socioA/catalogo',
        (s) => s.reply(200, pagina([])),
      );
    await montar(t);
    expect(find.text('Negocio verificado'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('ficha-vendedor')));
    await asentar(t);
    expect(find.text('Opiniones'), findsOneWidget);
  });

  testWidgets('explica qué pasa con la plata antes de comprar', (t) async {
    ficha();
    sucursales([]);
    await montar(t);
    expect(find.text('Tu plata queda protegida'), findsOneWidget);
    expect(find.textContaining('apartamos el importe'), findsOneWidget);
    expect(find.textContaining('mostrás un código'), findsOneWidget);
    expect(find.textContaining('vuelve sola a tu saldo'), findsOneWidget);
  });

  group('sucursales', () {
    testWidgets(
      'correcto: un solo mapa, el horario y «Cómo llegar» a la elegida',
      (t) async {
        final abridor = AbridorFalso();
        ficha();
        sucursales([
          sucursal(1),
          sucursal(2, nombre: 'Sucursal Sur', latitud: '-16.541000'),
        ]);
        await montar(
          t,
          extra: [abridorDeMapasProvider.overrideWithValue(abridor)],
        );
        expect(find.byType(MapaOsm), findsOneWidget);
        expect(find.text('Lun a Vie: 09:00 a 18:30'), findsNWidgets(2));
        await t.tap(find.text('Sucursal Sur'));
        await asentar(t);
        expect(find.byType(MapaOsm), findsOneWidget);
        await t.tap(find.byKey(const ValueKey('sucursal-como-llegar')));
        expect(
          abridor.abiertas.single.queryParameters['query'],
          '-16.54100,-68.13362',
        );
      },
    );

    testWidgets('límite: con muchas se ven tres y el resto con un toque', (
      t,
    ) async {
      ficha();
      sucursales([
        for (var i = 1; i <= 8; i++) sucursal(i, nombre: 'Sucursal $i'),
      ]);
      await montar(t);
      expect(find.text('Sucursal 3'), findsOneWidget);
      expect(find.text('Sucursal 4'), findsNothing);
      await t.tap(find.text('Ver las 8 sucursales'));
      await asentar(t);
      expect(find.text('Sucursal 8'), findsOneWidget);
    });

    for (final (caso, estado) in [
      ('no cargó ninguna', 200),
      ('el servidor todavía no tiene la operación', 501),
      ('404', 404),
    ]) {
      testWidgets('límite: $caso → dice cómo acordar la entrega', (t) async {
        ficha();
        sucursales([], estado: estado);
        await montar(t);
        expect(find.textContaining('no publicó sucursales'), findsOneWidget);
        expect(find.byType(MapaOsm), findsNothing);
      });
    }

    testWidgets(
      'inválido: 500 → lo dice sin tapar la ficha; reintentar las trae',
      (t) async {
        ficha();
        sucursales([], estado: 500);
        await montar(t);
        expect(
          find.textContaining('No pudimos traer las sucursales'),
          findsOneWidget,
        );
        expect(find.text('Bs 85,00'), findsOneWidget);
        sucursales([sucursal(1)]);
        await t.tap(find.byKey(const ValueKey('sucursales-reintentar')));
        await asentar(t);
        expect(find.text('Sucursal Centro'), findsOneWidget);
      },
    );
  });

  group('mensaje al comercio', () {
    testWidgets(
      'correcto: abre el hilo con el producto y el primer mensaje escrito, sin mandarlo',
      (t) async {
        ficha(fotos: ['/a']);
        sucursales([]);
        api.conversacion = conversacionCon(id: 'c1');
        await montar(t);
        await t.tap(find.byKey(const ValueKey('ficha-mensaje')));
        await asentar(t);
        expect(find.text('destino:hilo c1'), findsOneWidget);
        expect(api.llamadas, contains('iniciarConversacion'));
        expect(api.publicacionesDeInicio, [idDe(1)]);
        expect(api.enviados, isEmpty, reason: 'nunca sale solo');
        final c = ProviderScope.containerOf(
          t.element(find.text('destino:hilo c1')),
        );
        expect(
          c.read(borradorProvider('c1')),
          'Hola, ¿sigue disponible «Café de altura sintético»?',
        );
        expect(
          c.read(productosDeLosHilosProvider)['c1']!.producto.publicacionId,
          idDe(1),
        );
      },
    );

    testWidgets('inválido: si no se puede abrir, lo dice y sigue en la ficha', (
      t,
    ) async {
      ficha();
      sucursales([]);
      api.falloGeneral = FalloDelChat.desde(estado: 503, codigo: 'AP-CU151-03');
      await montar(t);
      await t.tap(find.byKey(const ValueKey('ficha-mensaje')));
      await asentar(t);
      expect(find.textContaining('No pudimos confirmar'), findsOneWidget);
      expect(find.byKey(const ValueKey('ficha-mensaje')), findsOneWidget);
    });
  });
}
