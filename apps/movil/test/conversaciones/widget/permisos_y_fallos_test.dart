import 'package:aportaya_diseno/organismos/chat/barra_de_composicion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/composicion_del_hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/envio_de_adjuntos.dart';
import 'package:aportaya_movil/pantallas/conversaciones/estado/proveedores.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/camara_identidad.dart';
import 'package:aportaya_movil/proveedores/ajustes_del_sistema.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/dispositivo_falso.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// R0 #7: cámara negada, motivo del fallo, «Reintentar» solo si sirve, «Editar»
/// y 413. Todo contra dobles declarados (regla 65).
void main() {
  late ApiFalsa api;
  late CamaraFalsa camara;
  late PermisoDeCamaraFalso permiso;
  late AjustesFalsos ajustes;
  var bytes = 10;

  setUp(() {
    api = ApiFalsa()..conversacion = conversacionCon();
    camara = CamaraFalsa();
    permiso = PermisoDeCamaraFalso();
    ajustes = AjustesFalsos();
    bytes = 10;
  });

  Future<void> montar(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        PantallaDeConversacion(
          conversacionId: conversacionSintetica,
          composicion: ComposicionDelHilo(
            conversacionId: conversacionSintetica,
            leerBytes: (_) async => List.filled(bytes, 7),
          ),
        ),
        api: api,
        extra: [
          camaraProvider.overrideWithValue(camara),
          permisoDeCamaraProvider.overrideWithValue(permiso),
          ajustesDelSistemaProvider.overrideWithValue(ajustes),
          esperaDeReintentoProvider.overrideWithValue((_) async {}),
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

  Future<void> escribirYEnviar(WidgetTester t, String texto) async {
    await t.enterText(find.widgetWithText(TextField, 'Mensaje'), texto);
    await t.pump();
    await t.tap(find.byTooltip('Enviar mensaje'));
    await t.pumpAndSettle();
  }

  group('cámara', () {
    testWidgets('correcto: con permiso abre la cámara TRASERA', (t) async {
      await montar(t);
      await adjuntar(t, TextosDelChat.camara);
      expect(camara.ultimaConEsDocumento, isTrue); // lente trasero del puerto
      expect(api.enviados.single.tipo, TipoMensaje.instantanea);
    });

    testWidgets('inválido: negada → explica, ofrece Ajustes y no abre', (
      t,
    ) async {
      permiso.otorgado = false;
      await montar(t);
      await adjuntar(t, TextosDelChat.camara);
      expect(find.text(TextosDelChat.sinCamara), findsOneWidget);
      await t.tap(find.text(TextosDelChat.abrirAjustes));
      await t.pumpAndSettle();
      expect(ajustes.abiertos, 1);
      expect(camara.llamadas, isEmpty);
      expect(api.subidas, isEmpty);
    });

    testWidgets('límite: negada y «Ahora no» → sin Ajustes; la galería sigue', (
      t,
    ) async {
      permiso.otorgado = false;
      await montar(t);
      await adjuntar(t, TextosDelChat.camara);
      await t.tap(find.text(TextosDelChat.ahoraNo));
      await t.pumpAndSettle();
      expect(ajustes.abiertos, 0);
      await adjuntar(t, TextosDelChat.galeria);
      expect(api.enviados.single.tipo, TipoMensaje.imagen);
      expect(permiso.pedidos, 1, reason: 'la galería no pide la cámara');
    });
  });

  group('burbuja fallida', () {
    testWidgets('409: dice el motivo, sin «Reintentar», con «Editar»', (
      t,
    ) async {
      api.respuestasDeEnvio.add(
        FalloDelChat.desde(estado: 409, codigo: 'AP-CU152-01'),
      );
      await montar(t);
      await escribirYEnviar(t, 'hola socio');
      expect(
        find.text(mensajeDelFallo(MotivoDelFallo.bloqueada)),
        findsOneWidget,
      );
      expect(find.text(TextosDelChat.reintentar), findsNothing);
      expect(find.text(TextosDelChat.editar), findsOneWidget);
    });

    testWidgets('sin red: «Reintentar» y «Editar» conviven', (t) async {
      api.respuestasDeEnvio.addAll([
        FalloDelChat.desde(),
        FalloDelChat.desde(),
        FalloDelChat.desde(),
      ]);
      await montar(t);
      await escribirYEnviar(t, 'hola socio');
      expect(find.text(TextosDelChat.reintentar), findsOneWidget);
      expect(find.text(TextosDelChat.editar), findsOneWidget);
    });

    testWidgets('«Editar» devuelve el texto al campo y saca la burbuja', (
      t,
    ) async {
      api.respuestasDeEnvio.add(
        FalloDelChat.desde(estado: 422, codigo: 'AP-CU152-02'),
      );
      await montar(t);
      await escribirYEnviar(t, 'hola socio');
      await t.tap(find.text(TextosDelChat.editar));
      await t.pumpAndSettle();
      final campo = t.widget<BarraDeComposicion>(
        find.byType(BarraDeComposicion),
      );
      expect(campo.controlador.text, 'hola socio');
      expect(find.text(TextosDelChat.editar), findsNothing);
      expect(find.text('hola socio'), findsOneWidget); // solo en el campo
    });

    testWidgets('adjunto fallido: «Descartar», no «Editar»', (t) async {
      api.respuestasDeEnvio.add(
        FalloDelChat.desde(estado: 409, codigo: 'AP-CU152-01'),
      );
      await montar(t);
      await adjuntar(t, TextosDelChat.galeria);
      expect(find.text(TextosDelChat.descartar), findsOneWidget);
      await t.tap(find.text(TextosDelChat.descartar));
      await t.pumpAndSettle();
      expect(find.text(TextosDelChat.adjuntoEnCamino), findsNothing);
    });
  });

  group('tamaño y 413', () {
    testWidgets('límite: justo en el tope se sube', (t) async {
      bytes = topeDeAdjuntoEnBytes;
      await montar(t);
      await adjuntar(t, TextosDelChat.galeria);
      expect(api.subidas, hasLength(1));
    });

    testWidgets('inválido: un byte de más no sale del teléfono', (t) async {
      bytes = topeDeAdjuntoEnBytes + 1;
      await montar(t);
      await adjuntar(t, TextosDelChat.galeria);
      expect(api.subidas, isEmpty);
      expect(
        find.text(mensajeDelFallo(MotivoDelFallo.adjuntoNoAdmitido)),
        findsOneWidget,
      );
    });

    testWidgets('413 del servidor: mismo mensaje accionable', (t) async {
      api.fallosDeSubida.add(FalloDelChat.desde(estado: 413));
      await montar(t);
      await adjuntar(t, TextosDelChat.galeria);
      expect(
        find.text(mensajeDelFallo(MotivoDelFallo.adjuntoNoAdmitido)),
        findsOneWidget,
      );
    });
  });
}
