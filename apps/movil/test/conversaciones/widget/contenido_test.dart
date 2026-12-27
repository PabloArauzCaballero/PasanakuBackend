import 'package:aportaya_movil/pantallas/conversaciones/contenido/contenido_del_mensaje.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/reproductor_falso.dart';
import '../apoyo/sinteticos.dart';

Map<String, Object?> _adjunto(String tipo, {int? duracionMs}) => {
  'adjunto': {
    'adjuntoId': 'adj-$tipo',
    'tipoDetectado': tipo,
    'bytes': 1000,
    'duracionMs': ?duracionMs,
    'ancho': 800,
    'alto': 600,
  },
};

/// Lo recibido contra los dobles (regla 65): REST y reproductor.
void main() {
  late ApiFalsa api;
  late ReproductorFalso reproductor;

  setUp(() {
    reproductor = ReproductorFalso();
    api = ApiFalsa()
      ..conversacion = conversacionCon()
      ..mensajes = PaginaDeMensajes(
        [
          mensajeSintetico(1, tipo: 'IMAGEN', extra: _adjunto('image/jpeg')),
          mensajeSintetico(
            2,
            tipo: 'AUDIO',
            texto: '',
            extra: {..._adjunto('audio/mp4', duracionMs: 42000), 'texto': null},
          ),
        ],
        hayAnteriores: false,
        hayPosteriores: false,
      );
  });

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        const PantallaDeConversacion(
          conversacionId: conversacionSintetica,
          contenido: contenidoDelMensaje,
        ),
        api: api,
        extra: [
          fabricaDeReproductorProvider.overrideWithValue(() => reproductor),
        ],
      ),
    );
    await t.pumpAndSettle();
  }

  testWidgets(
    'la foto se baja con la sesión y, si no carga, ofrece reintentar',
    (t) async {
      await montar(t);
      expect(api.llamadas, contains('verContenidoDeAdjunto'));
      expect(api.llamadas, isNot(contains('verAdjunto')));
      // Los bytes del doble no son una imagen: se ve el respaldo accionable.
      expect(find.text(TextosDelChat.fotoNoCargo), findsOneWidget);
    },
  );

  testWidgets(
    'el audio se anuncia con su duración y alterna reproducir/pausa',
    (t) async {
      await montar(t);
      expect(find.byTooltip('Reproducir audio de 0:42'), findsOneWidget);
      await t.tap(find.byTooltip('Reproducir audio de 0:42'));
      await t.pumpAndSettle();
      expect(reproductor.cargados, [(3, 'audio/mp4')]);
      expect(find.text('0:21 / 0:42'), findsOneWidget);
      await t.tap(find.byTooltip('Pausar audio de 0:42'));
      await t.pumpAndSettle();
      expect(reproductor.pausas, 1);
      final bajadas = api.llamadas.length;
      await t.tap(find.byTooltip('Reproducir audio de 0:42'));
      await t.pumpAndSettle();
      expect(reproductor.veces, 2);
      expect(api.llamadas, hasLength(bajadas), reason: 'no se baja otra vez');
    },
  );

  testWidgets('si el archivo no se puede reproducir, lo dice', (t) async {
    await montar(t);
    reproductor.falla = StateError('formato');
    await t.tap(find.byTooltip('Reproducir audio de 0:42'));
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.audioNoSuena), findsOneWidget);
    expect(find.byTooltip('Reproducir audio de 0:42'), findsOneWidget);
  });

  testWidgets('si la bajada falla, el audio lo dice y vuelve a «reproducir»', (
    t,
  ) async {
    await montar(t);
    api.falloGeneral = FalloDelChat.desde(estado: 503);
    await t.tap(find.byTooltip('Reproducir audio de 0:42'));
    await t.pumpAndSettle();
    expect(
      find.text(mensajeDelFallo(MotivoDelFallo.servicioNoDisponible)),
      findsOneWidget,
    );
    expect(find.byTooltip('Reproducir audio de 0:42'), findsOneWidget);
  });

  testWidgets('R0 #2: el botón del audio es alcanzable con lector dentro de la '
      'burbuja, y la burbuja dice que es un audio', (t) async {
    final h = t.ensureSemantics();
    await montar(t);
    expect(
      t.getSemantics(find.byTooltip('Reproducir audio de 0:42')),
      isSemantics(
        tooltip: 'Reproducir audio de 0:42',
        isButton: true,
        hasTapAction: true,
      ),
    );
    expect(
      find.bySemanticsLabel(RegExp(r'^Socio\. Audio de 0:42\. ')),
      findsOneWidget,
    );
    h.dispose();
  });
}
