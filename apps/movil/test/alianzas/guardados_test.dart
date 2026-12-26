import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/dominio/puertos/ubicacion_del_dispositivo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../conversaciones/apoyo/api_falsa.dart';
import '../conversaciones/apoyo/dispositivo_falso.dart';
import '../conversaciones/apoyo/sinteticos.dart';
import 'doble_de_la_tienda.dart';

/// H1.S2 y H2.S1.M6 · guardar, buscar por ubicación y la bandeja, contra el DOBLE de publicidad
/// 3.0.0 (`…/guardado`, `/publicidad/guardados`, `lat`/`lon`/`radioKm`).
void main() {
  late Dio dio;
  late DioAdapter adaptador;
  late List<RequestOptions> pedidos;
  setUp(() {
    final d = dobleDeLaTienda();
    dio = d.dio;
    adaptador = d.adaptador;
    pedidos = d.pedidos;
    adaptador.onGet(
      '/publicidad/categorias',
      (s) => s.reply(200, categorias()),
    );
  });

  void catalogo({bool? guardada, Map<String, dynamic>? cerca}) =>
      adaptador.onGet(
        '/publicidad/catalogo',
        (s) => s.reply(
          200,
          pagina([publicacion(1, guardada: guardada, cercania: cerca)]),
        ),
      );
  final boton = find.byKey(ValueKey('guardar-${idDe(1)}'));
  final ruta = '/publicidad/catalogo/${idDe(1)}/guardado';
  Iterable<String> cambios() =>
      pedidos.where((p) => p.path == ruta).map((p) => p.method);

  group('guardar', () {
    testWidgets(
      'correcto: marca al tocar, lo confirma con PUT y se quita con DELETE',
      (t) async {
        catalogo(guardada: false);
        adaptador
          ..onPut(ruta, (s) => s.reply(204, null))
          ..onDelete(ruta, (s) => s.reply(204, null));
        await montarTienda(t, dio);
        await asentar(t);
        await t.tap(boton);
        await t.pump();
        expect(find.byIcon(IconosDeMarca.guardado), findsOneWidget);
        await asentar(t);
        await t.tap(boton);
        await asentar(t);
        expect(find.byIcon(IconosDeMarca.guardado), findsNothing);
        expect(cambios(), ['PUT', 'DELETE']);
      },
    );

    testWidgets(
      'límite: dos toques seguidos hacen un pedido; si el servidor no lo informa, no se ofrece',
      (t) async {
        catalogo(guardada: false);
        adaptador.onPut(
          ruta,
          (s) => s.reply(204, null, delay: const Duration(seconds: 1)),
        );
        await montarTienda(t, dio);
        await asentar(t);
        await t.tap(boton);
        await t.pump();
        await t.tap(boton);
        await t.pump(const Duration(seconds: 2));
        expect(cambios(), ['PUT']);
        expect(find.byIcon(IconosDeMarca.guardado), findsOneWidget);
      },
    );

    testWidgets(
      'límite: un servidor sin guardados (2.0.0) no muestra el botón',
      (t) async {
        catalogo();
        await montarTienda(t, dio);
        await asentar(t);
        expect(boton, findsNothing);
        expect(
          find.byKey(const ValueKey('tienda-guardados')),
          findsNothing,
          reason: 'tampoco la entrada a la lista',
        );
      },
    );

    testWidgets(
      'la entrada a los guardados aparece sin correr a los otros accesos',
      (t) async {
        catalogo(guardada: false);
        await montarTienda(t, dio);
        final entrada = find.byKey(const ValueKey('tienda-guardados'));
        final otros = [
          find.byKey(const ValueKey('abrir-mensajes')),
          find.byKey(const ValueKey('tienda-mis-compras')),
        ];
        expect(entrada, findsNothing, reason: 'el catálogo todavía no llegó');
        final antes = [for (final o in otros) t.getRect(o)];
        await asentar(t);
        expect(entrada, findsOneWidget);
        expect([for (final o in otros) t.getRect(o)], antes);
      },
    );

    testWidgets(
      'inválido: si el servidor lo rechaza vuelve como estaba y dice por qué',
      (t) async {
        catalogo(guardada: false);
        adaptador.onPut(ruta, (s) => s.reply(422, rechazo('AP-CU169-01')));
        await montarTienda(t, dio);
        await asentar(t);
        await t.tap(boton);
        await asentar(t);
        expect(find.byIcon(IconosDeMarca.guardado), findsNothing);
        expect(
          find.textContaining('Llegaste al máximo de ofertas guardadas'),
          findsOneWidget,
        );
      },
    );
  });

  group('lista de guardados', () {
    testWidgets(
      'correcto: las muestra marcadas; la que ya no se vende lo dice',
      (t) async {
        adaptador.onGet(
          '/publicidad/guardados',
          (s) => s.reply(200, {
            'items': [
              for (final (n, hay) in [(1, true), (2, false)])
                {
                  'publicacion': publicacion(n, titulo: 'Guardada $n'),
                  'disponible': hay,
                  'guardadoEn': '2026-12-20T12:00:00Z',
                },
            ],
            'proximoCursor': null,
          }),
        );
        await montarTienda(t, dio, inicial: '/alianzas/tienda/guardados');
        await asentar(t);
        expect(find.text('Guardada 1'), findsOneWidget);
        expect(find.byIcon(IconosDeMarca.guardado), findsNWidgets(2));
        expect(find.text('Ya no está a la venta'), findsOneWidget);
      },
    );

    testWidgets('límite: vacía orienta', (t) async {
      adaptador.onGet(
        '/publicidad/guardados',
        (s) => s.reply(200, {'items': <Object>[], 'proximoCursor': null}),
      );
      await montarTienda(t, dio, inicial: '/alianzas/tienda/guardados');
      await asentar(t);
      expect(find.text('Todavía no guardaste nada'), findsOneWidget);
    });

    testWidgets('correcto: si el servidor lo ofrece, está a un toque', (
      t,
    ) async {
      catalogo(guardada: false);
      adaptador.onGet(
        '/publicidad/guardados',
        (s) => s.reply(200, {'items': <Object>[], 'proximoCursor': null}),
      );
      await montarTienda(t, dio);
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('tienda-guardados')));
      await asentar(t);
      expect(find.text('Todavía no guardaste nada'), findsOneWidget);
    });

    for (final estado in [404, 501]) {
      testWidgets('inválido: $estado dice que todavía no está', (t) async {
        adaptador.onGet(
          '/publicidad/guardados',
          (s) => s.reply(estado, rechazo('AP-INT-$estado')),
        );
        await montarTienda(t, dio, inicial: '/alianzas/tienda/guardados');
        await asentar(t);
        expect(
          find.textContaining('todavía no está disponible'),
          findsOneWidget,
        );
      });
    }
  });

  group('ubicación', () {
    Future<UbicacionFalsa> abrir(WidgetTester t) async {
      final gps = UbicacionFalsa();
      catalogo(cerca: cercania(3));
      await montarTienda(
        t,
        dio,
        tamano: const Size(412, 1600),
        extra: [ubicacionDelDispositivoProvider.overrideWithValue(gps)],
      );
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('tienda-ubicacion')));
      await asentar(t);
      return gps;
    }

    testWidgets(
      'correcto: manda el punto redondeado a dos decimales y el radio, nunca el exacto',
      (t) async {
        await abrir(t);
        await t.tap(find.byKey(const ValueKey('ubicacion-gps')));
        await asentar(t);
        await t.tap(find.text('5 km'));
        await t.pump();
        await t.tap(find.text('Ver resultados'));
        await asentar(t);
        final q = consultasDelCatalogo(pedidos).last;
        expect(q['lat'], matches(RegExp(r'^-16\.\d{2}$')));
        expect(q['lon'], matches(RegExp(r'^-68\.\d{2}$')));
        expect(q['radioKm'], 5);
        expect(find.text('Hasta 5 km'), findsOneWidget);
        expect(find.text('a 3 km · La Paz'), findsOneWidget);
        await t.tap(find.byTooltip('Quitar Hasta 5 km'));
        await asentar(t);
        expect(consultasDelCatalogo(pedidos).last.containsKey('lat'), isFalse);
      },
    );

    testWidgets(
      'inválido: un servidor que ignora la ubicación no se muestra como filtrado',
      (t) async {
        await abrir(t);
        catalogo();
        await t.tap(find.byKey(const ValueKey('ubicacion-gps')));
        await asentar(t);
        await t.tap(find.text('Ver resultados'));
        await asentar(t);
        expect(
          find.textContaining('todavía no está disponible'),
          findsOneWidget,
        );
        expect(find.byKey(ValueKey('publicacion-${idDe(1)}')), findsNothing);
        await t.tap(find.byKey(const ValueKey('tienda-ver-toda')));
        await asentar(t);
        expect(find.byKey(ValueKey('publicacion-${idDe(1)}')), findsOneWidget);
      },
    );

    testWidgets('límite: sin elegir un punto no se busca y dice qué falta', (
      t,
    ) async {
      await abrir(t);
      final antes = consultasDelCatalogo(pedidos).length;
      await t.tap(find.text('Ver resultados'));
      await asentar(t);
      expect(
        find.text('Tocá el mapa para elegir una zona, o usá tu ubicación.'),
        findsOneWidget,
      );
      expect(consultasDelCatalogo(pedidos).length, antes);
    });

    testWidgets('inválido: sin permiso lo explica y el mapa sigue sirviendo', (
      t,
    ) async {
      final gps = await abrir(t);
      gps.lectura = const LecturaDeUbicacion.sin(
        MotivoSinUbicacion.permisoBloqueado,
      );
      await t.tap(find.byKey(const ValueKey('ubicacion-gps')));
      await asentar(t);
      expect(find.textContaining('No tenemos permiso'), findsOneWidget);
      await t.tapAt(
        t.getCenter(find.bySemanticsLabel(RegExp('OpenStreetMap'))) -
            const Offset(40, 80),
      );
      await t.pump(const Duration(milliseconds: 400));
      await t.tap(find.text('Ver resultados'));
      await asentar(t);
      expect(consultasDelCatalogo(pedidos).last.containsKey('lat'), isTrue);
    });
  });

  testWidgets('la bandeja está a un toque, con cuántos hay sin leer', (
    t,
  ) async {
    catalogo();
    final api = ApiFalsa()
      ..lista = PaginaDeConversaciones([
        conversacionCon(noLeidos: 2),
        conversacionCon(id: 'c2', noLeidos: 1),
      ]);
    await montarTienda(
      t,
      dio,
      extra: [apiDeConversacionesProvider.overrideWithValue(api)],
    );
    await asentar(t);
    expect(find.byTooltip('Mensajes, 3 sin leer'), findsOneWidget);
    expect(find.text('3'), findsOneWidget);
    await t.tap(find.byKey(const ValueKey('abrir-mensajes')));
    await asentar(t);
    expect(find.text('destino:bandeja'), findsOneWidget);
  });
}
