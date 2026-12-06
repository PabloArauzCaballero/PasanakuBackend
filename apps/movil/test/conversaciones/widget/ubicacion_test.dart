import 'package:aportaya_movil/dominio/puertos/ubicacion_del_dispositivo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/contenido/contenido_del_mensaje.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_ubicacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:aportaya_movil/proveedores/ajustes_del_sistema.dart';
import 'package:flutter/gestures.dart';
import 'package:flutter/material.dart';
import 'package:flutter_map/flutter_map.dart';
import 'package:flutter_riverpod/misc.dart' show Override;
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/dispositivo_falso.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// «Enviar ubicación» y la tarjeta en la burbuja, contra dobles (regla 65): GPS,
/// REST, Ajustes y apertura de mapas. Sin teselas (sin red en pruebas).
void main() {
  late ApiFalsa api;
  late UbicacionFalsa gps;
  late AjustesFalsos ajustes;
  late AbridorFalso abridor;

  setUp(() {
    api = ApiFalsa()..conversacion = conversacionCon();
    gps = UbicacionFalsa();
    ajustes = AjustesFalsos();
    abridor = AbridorFalso();
  });

  List<Override> extra() => [
    ubicacionDelDispositivoProvider.overrideWithValue(gps),
    ajustesDelSistemaProvider.overrideWithValue(ajustes),
    abridorDeMapasProvider.overrideWithValue(abridor),
    teselasDelMapaProvider.overrideWithValue(false),
  ];

  Future<void> abrirPantalla(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        Builder(
          builder: (context) => Scaffold(
            body: TextButton(
              onPressed: () => context.push('/conversaciones/c1/ubicacion'),
              child: const Text('abrir'),
            ),
          ),
        ),
        api: api,
        extra: extra(),
        rutas: [
          GoRoute(
            path: '/conversaciones/:id/ubicacion',
            builder: (_, s) =>
                PantallaDeUbicacion(conversacionId: s.pathParameters['id']!),
          ),
        ],
      ),
    );
    await t.tap(find.text('abrir'));
    await t.pumpAndSettle();
  }

  testWidgets('con GPS: «Usar mi ubicación», texto opcional y enviar', (
    t,
  ) async {
    await abrirPantalla(t);
    expect(find.text('© OpenStreetMap contributors'), findsOneWidget);
    await t.tap(find.text(TextosDelChat.miUbicacion));
    await t.pumpAndSettle();
    expect(find.text('-16.49554, -68.13362'), findsOneWidget);
    await t.enterText(find.byType(TextField), 'puerta verde');
    await t.tap(find.text(TextosDelChat.enviarUbicacion).last);
    await t.pumpAndSettle();
    final e = api.enviados.single;
    expect(e.tipo, TipoMensaje.ubicacion);
    expect(e.aJson()['ubicacion'], {
      'latitud': '-16.49554',
      'longitud': '-68.13362',
      'etiqueta': 'puerta verde',
    });
    expect(find.text('abrir'), findsOneWidget, reason: 'volvió al hilo');
  });

  testWidgets('sin GPS: lo dice y el punto se elige tocando el mapa', (
    t,
  ) async {
    gps.lectura = const LecturaDeUbicacion.sin(MotivoSinUbicacion.sinSenal);
    await abrirPantalla(t);
    await t.tap(find.text(TextosDelChat.enviarUbicacion).last);
    await t.pump();
    expect(api.enviados, isEmpty, reason: 'sin punto no se puede enviar');
    await t.tap(find.text(TextosDelChat.miUbicacion));
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.sinGps), findsOneWidget);
    // El aviso flota sobre los botones mientras dura; se cierra como lo haría la persona.
    ScaffoldMessenger.of(
      t.element(find.byType(FlutterMap)),
    ).hideCurrentSnackBar();
    await t.pumpAndSettle();
    await t.tapAt(t.getCenter(find.byType(FlutterMap)));
    // flutter_map confirma el toque simple cuando vence el plazo del doble toque.
    await t.pump(kDoubleTapTimeout + const Duration(milliseconds: 50));
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.tocaElMapa), findsNothing);
    await t.tap(find.text(TextosDelChat.enviarUbicacion).last);
    await t.pumpAndSettle();
    expect(api.enviados.single.ubicacion, isNotNull);
  });

  testWidgets('permiso bloqueado: explica y ofrece Ajustes', (t) async {
    gps.lectura = const LecturaDeUbicacion.sin(
      MotivoSinUbicacion.permisoBloqueado,
    );
    await abrirPantalla(t);
    await t.tap(find.text(TextosDelChat.miUbicacion));
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.sinUbicacion), findsOneWidget);
    await t.tap(find.text(TextosDelChat.abrirAjustes));
    await t.pumpAndSettle();
    expect(ajustes.abiertos, 1);
  });

  testWidgets(
    'en la burbuja: tarjeta con coordenadas y «Abrir en Google Maps»',
    (t) async {
      api.mensajes = PaginaDeMensajes(
        [
          mensajeSintetico(
            1,
            tipo: 'UBICACION',
            extra: {
              'texto': null,
              'ubicacion': {
                'latitud': '-16.49554',
                'longitud': '-68.13362',
                'etiqueta': 'Depósito',
              },
            },
          ),
        ],
        hayAnteriores: false,
        hayPosteriores: false,
      );
      telefono(t);
      await t.pumpWidget(
        montarChat(
          const PantallaDeConversacion(
            conversacionId: conversacionSintetica,
            contenido: contenidoDelMensaje,
          ),
          api: api,
          extra: extra(),
        ),
      );
      await t.pumpAndSettle();
      expect(find.text('-16.49554, -68.13362'), findsOneWidget);
      expect(
        find.text('Abrir en Apple Maps'),
        findsNothing,
        reason: 'no es iOS',
      );
      await t.tap(find.text('Abrir en Google Maps'));
      expect(abridor.abiertas.single.host, 'www.google.com');
      expect(
        abridor.abiertas.single.queryParameters['query'],
        '-16.49554,-68.13362',
      );
    },
  );
}
