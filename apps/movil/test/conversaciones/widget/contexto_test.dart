import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/alianzas/pantalla_publicacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/envios.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/producto_del_hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/presentacion/resumen.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../alianzas/doble_de_la_tienda.dart';
import '../../comun.dart';
import '../apoyo/api_falsa.dart';
import '../apoyo/grabadora_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// H3.S1.M2 y M3 · el producto como contexto del hilo y el primer mensaje sugerido.
ProductoDelHilo _producto(int n) => (
  publicacionId: idDe(n),
  titulo: 'Producto $n',
  precio: '85.00',
  moneda: 'BOB',
  foto: null,
);

Conversacion _con({int ultimaSecuencia = 0, String? origen, Mensaje? ultimo}) {
  final c = conversacionCon(id: 'c1');
  return Conversacion(
    conversacionId: c.conversacionId,
    socioId: c.socioId,
    nombreSocio: c.nombreSocio,
    nombreCliente: c.nombreCliente,
    miLado: c.miLado,
    activa: true,
    bloqueadaPorMi: false,
    bloqueadaPorElOtroLado: false,
    ultimaSecuencia: ultimaSecuencia,
    ultimaVersion: 0,
    noLeidos: 0,
    creadaEn: c.creadaEn,
    publicacionOrigenId: origen,
    ultimoMensaje: ultimo,
  );
}

void main() {
  group('el primer mensaje sugerido', () {
    late ProviderContainer c;
    setUp(() async {
      final sesion = await sesionActivaDePrueba();
      c = ProviderContainer(
        overrides: [sesionProvider.overrideWithValue(sesion)],
      );
      addTearDown(c.dispose);
    });
    String borrador() => c.read(borradorProvider('c1'));
    void abrir(int n, {Conversacion? en}) => c
        .read(productosDeLosHilosProvider.notifier)
        .abrirCon(en ?? _con(), _producto(n), '¿Sigue «$n»?');

    test('correcto: en una conversación nueva queda escrito', () {
      abrir(1);
      expect(borrador(), '¿Sigue «1»?');
    });
    test('límite: otro producto reemplaza la sugerencia intacta', () {
      abrir(1);
      abrir(2);
      expect(borrador(), '¿Sigue «2»?');
      expect(
        c.read(productosDeLosHilosProvider)['c1']!.producto.titulo,
        'Producto 2',
      );
    });
    test(
      'límite: el aviso que deja el servidor al abrir no es haber hablado',
      () {
        abrir(
          1,
          en: _con(
            ultimaSecuencia: 1,
            origen: idDe(1),
            ultimo: mensajeSintetico(1, esMio: true, tipo: 'SISTEMA'),
          ),
        );
        expect(borrador(), '¿Sigue «1»?');
      },
    );
    test('límite: si ya hablaron de este producto no vuelve a sugerir', () {
      abrir(1, en: _con(ultimaSecuencia: 4, origen: idDe(1)));
      expect(borrador(), isEmpty);
      abrir(2, en: _con(ultimaSecuencia: 4, origen: idDe(1)));
      expect(borrador(), '¿Sigue «2»?');
    });
    test('inválido: nunca pisa lo que la persona escribió', () {
      c.read(borradorProvider('c1').notifier).fijar('¿Tienen talle 40?');
      abrir(1);
      expect(borrador(), '¿Tienen talle 40?');
    });
  });

  testWidgets(
    'el aviso del servidor no se muestra como escrito por la persona',
    (t) async {
      final aviso = mensajeSintetico(
        1,
        esMio: true,
        tipo: 'SISTEMA',
        texto: 'Consulta sobre un producto',
      );
      expect(resumenDe(aviso), 'Consulta sobre un producto');
      telefono(t);
      await t.pumpWidget(
        montarChat(
          const PantallaDeConversacion(conversacionId: 'c1'),
          api: ApiFalsa()
            ..conversacion = _con(ultimaSecuencia: 1)
            ..mensajes = PaginaDeMensajes(
              [aviso],
              hayAnteriores: false,
              hayPosteriores: false,
            ),
        ),
      );
      await asentar(t);
      expect(find.text('Consulta sobre un producto'), findsOneWidget);
      expect(find.byType(BurbujaDeMensaje), findsNothing);
      expect(find.textContaining('Enviado'), findsNothing);
    },
  );

  group('la cinta del producto', () {
    Future<void> montar(WidgetTester t, {int estado = 200}) async {
      final (:dio, :adaptador, pedidos: _) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/catalogo/${idDe(1)}',
        (s) => s.reply(
          estado,
          estado == 200 ? publicacion(1) : rechazo('AP-NADA-01'),
        ),
      );
      telefono(t);
      await t.pumpWidget(
        montarChat(
          const PantallaDeConversacion(conversacionId: 'c1'),
          api: ApiFalsa()..conversacion = _con(origen: idDe(1)),
          extra: [dioProvider.overrideWithValue(dio)],
        ),
      );
      await asentar(t);
    }

    testWidgets(
      'correcto: al volver otro día, sale del origen que guardó el servidor',
      (t) async {
        await montar(t);
        expect(find.byKey(const ValueKey('hilo-producto')), findsOneWidget);
        expect(find.text('Bs 85,00'), findsOneWidget);
        expect(find.text('Café de altura sintético'), findsOneWidget);
      },
    );

    testWidgets(
      'límite: si la oferta ya no está (404), el hilo se ve sin la cinta',
      (t) async {
        await montar(t, estado: 404);
        expect(find.byKey(const ValueKey('hilo-producto')), findsNothing);
        expect(find.text('Ferretería Sintética'), findsOneWidget);
      },
    );
  });

  testWidgets(
    'con el enrutador real: ficha → hilo → tocar el producto → ficha, y se puede volver a escribir',
    (t) async {
      final (:dio, :adaptador, pedidos: _) = dobleDeLaTienda();
      adaptador.onGet(
        '/publicidad/catalogo/${idDe(1)}',
        (s) => s.reply(200, publicacion(1)),
      );
      telefono(t);
      final sesion = await sesionActivaDePrueba();
      final enrutador = crearEnrutador(
        inicial: '/alianzas/tienda/${idDe(1)}',
        sesion: sesion,
      );
      addTearDown(enrutador.dispose);
      await t.pumpWidget(
        ProviderScope(
          retry: (_, _) => null,
          overrides: [
            almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
            dioProvider.overrideWithValue(dio),
            sesionProvider.overrideWithValue(sesion),
            apiDeConversacionesProvider.overrideWithValue(
              ApiFalsa()..conversacion = _con(),
            ),
            marcosEnVivoProvider.overrideWithValue(const Stream.empty()),
            grabadoraDeAudioProvider.overrideWithValue(GrabadoraFalsa()),
            teselasDelMapaProvider.overrideWithValue(false),
          ],
          child: MaterialApp.router(
            routerConfig: enrutador,
            theme: temaDesde(Tokens.claro, Brightness.light),
          ),
        ),
      );
      await asentar(t);
      await t.tap(find.byKey(const ValueKey('ficha-mensaje')));
      await t.pumpAndSettle();
      expect(find.byType(PantallaDeConversacion), findsOneWidget);
      expect(
        find.text('Hola, ¿sigue disponible «Café de altura sintético»?'),
        findsOneWidget,
      );
      await t.tap(find.byKey(const ValueKey('hilo-producto')));
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
      expect(find.byType(PantallaPublicacion).hitTestable(), findsOneWidget);
      await t.tap(find.byKey(const ValueKey('ficha-mensaje')));
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
      expect(find.byType(PantallaDeConversacion).hitTestable(), findsOneWidget);
    },
  );
}
