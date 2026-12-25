import 'package:aportaya_movil/dominio/puertos/grabadora_de_audio.dart';
import 'package:aportaya_movil/pantallas/conversaciones/composicion_del_hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/camara_identidad.dart';
import 'package:aportaya_movil/proveedores/ajustes_del_sistema.dart';
import 'package:aportaya_diseno/organismos/chat/boton_de_microfono.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/dispositivo_falso.dart';
import '../apoyo/grabadora_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// Adjuntos contra dobles declarados (regla 65): REST, cámara, micrófono y Ajustes.
void main() {
  late ApiFalsa api;
  late CamaraFalsa camara;
  late GrabadoraFalsa grabadora;
  late AjustesFalsos ajustes;

  setUp(() {
    api = ApiFalsa()..conversacion = conversacionCon();
    camara = CamaraFalsa();
    grabadora = GrabadoraFalsa();
    ajustes = AjustesFalsos();
  });

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        PantallaDeConversacion(
          conversacionId: conversacionSintetica,
          composicion: ComposicionDelHilo(
            conversacionId: conversacionSintetica,
            leerBytes: (_) async => List.filled(10, 7),
          ),
        ),
        api: api,
        extra: [
          camaraProvider.overrideWithValue(camara),
          permisoDeCamaraProvider.overrideWithValue(PermisoDeCamaraFalso()),
          grabadoraDeAudioProvider.overrideWithValue(grabadora),
          ajustesDelSistemaProvider.overrideWithValue(ajustes),
        ],
      ),
    );
    await t.pumpAndSettle();
  }

  Future<void> adjuntar(WidgetTester t, String opcion) async {
    await t.tap(find.byTooltip('Adjuntar foto, cámara o ubicación'));
    await t.pumpAndSettle();
    await t.tap(find.text(opcion));
    await t.pumpAndSettle();
  }

  testWidgets(
    'galería: sube y manda IMAGEN con el adjunto; el nombre no lleva la ruta',
    (t) async {
      await montar(t);
      await adjuntar(t, TextosDelChat.galeria);
      expect(api.subidas.single.nombre, 'foto.jpg');
      expect(api.enviados.single.tipo, TipoMensaje.imagen);
      expect(api.enviados.single.adjuntoId, isNotNull);
    },
  );

  testWidgets('cámara: instantánea', (t) async {
    await montar(t);
    await adjuntar(t, TextosDelChat.camara);
    expect(camara.llamadas, ['capturar']);
    expect(api.enviados.single.tipo, TipoMensaje.instantanea);
  });

  testWidgets('422 del adjunto: mensaje accionable y no se manda nada', (
    t,
  ) async {
    api.fallosDeSubida.add(
      FalloDelChat.desde(estado: 422, codigo: 'AP-CU152-03'),
    );
    await montar(t);
    await adjuntar(t, TextosDelChat.galeria);
    expect(
      find.text(mensajeDelFallo(MotivoDelFallo.adjuntoNoAdmitido)),
      findsOneWidget,
    );
    expect(api.enviados, isEmpty);
  });

  testWidgets('sin red al subir: «Reintentar» usa el mismo archivo', (t) async {
    api.fallosDeSubida.add(FalloDelChat.desde());
    await montar(t);
    await adjuntar(t, TextosDelChat.galeria);
    await t.tap(find.text(TextosDelChat.reintentar));
    await t.pumpAndSettle();
    expect(api.subidas, hasLength(2));
    expect(api.subidas.last.bytes, api.subidas.first.bytes);
    expect(api.enviados.single.tipo, TipoMensaje.imagen);
  });

  testWidgets('audio: tocar el micrófono graba y «Enviar audio» sube y manda', (
    t,
  ) async {
    await montar(t);
    await t.tap(find.byType(BotonDeMicrofono));
    await t.pumpAndSettle();
    expect(find.textContaining('de 5:00'), findsOneWidget);
    await t.tap(find.byType(BotonDeMicrofono));
    await t.pumpAndSettle();
    expect(api.subidas.single.nombre, 'audio.m4a');
    expect(api.subidas.single.duracionMs, isNotNull);
    expect(api.enviados.single.tipo, TipoMensaje.audio);
  });

  testWidgets('sin permiso de micrófono: explica y ofrece Ajustes', (t) async {
    grabadora.permiso = PermisoDeMicrofono.denegado;
    await montar(t);
    await t.tap(find.byType(BotonDeMicrofono));
    await t.pumpAndSettle();
    expect(find.text(TextosDelChat.sinMicrofono), findsOneWidget);
    await t.tap(find.text(TextosDelChat.abrirAjustes));
    await t.pumpAndSettle();
    expect(ajustes.abiertos, 1);
    expect(api.subidas, isEmpty);
  });

  testWidgets('conversación bloqueada: la barra no envía', (t) async {
    api.conversacion = conversacionCon(bloqueada: true);
    await montar(t);
    await t.tap(find.byType(BotonDeMicrofono), warnIfMissed: false);
    await t.pumpAndSettle();
    expect(grabadora.llamadas, isEmpty);
  });
}
