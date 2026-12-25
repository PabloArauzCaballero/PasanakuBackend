import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_mensajes.dart';
import 'package:aportaya_movil/pantallas/conversaciones/presentacion/hoja_de_denuncia.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// Denuncia y visto global contra el doble del REST (regla 65).
void main() {
  late ApiFalsa api;

  setUp(() {
    api = ApiFalsa()
      ..conversacion = conversacionCon()
      ..mensajes = PaginaDeMensajes(
        [mensajeSintetico(1, texto: 'mensaje molesto')],
        hayAnteriores: false,
        hayPosteriores: false,
      );
  });

  Future<void> abrirDenuncia(WidgetTester t) async {
    telefono(t);
    await t.pumpWidget(
      montarChat(
        Builder(
          builder: (context) => PantallaDeConversacion(
            conversacionId: conversacionSintetica,
            alDenunciar: (m) => denunciar(context, m),
          ),
        ),
        api: api,
      ),
    );
    await t.pumpAndSettle();
    await t.longPress(find.text('mensaje molesto'));
    await t.pumpAndSettle();
    await t.tap(find.text(TextosDelChat.denunciar));
    await t.pumpAndSettle();
  }

  Finder botonDenunciar() => find.text(TextosDelChat.denunciar).last;

  testWidgets('elegir motivo, contar más y denunciar', (t) async {
    await abrirDenuncia(t);
    await t.tap(botonDenunciar());
    await t.pump();
    expect(
      api.llamadas.where((l) => l.startsWith('denunciarMensaje')),
      isEmpty,
    );
    await t.tap(find.text('Spam o publicidad'));
    await t.enterText(find.byType(TextField).last, 'manda publicidad');
    await t.tap(botonDenunciar());
    await t.pumpAndSettle();
    expect(api.llamadas, contains('denunciarMensaje:SPAM'));
    expect(find.text(TextosDelChat.denunciaEnviada), findsOneWidget);
  });

  testWidgets('ya denunciado (AP-CU158-02): lo dice y conserva lo escrito', (
    t,
  ) async {
    await abrirDenuncia(t);
    api.falloGeneral = FalloDelChat.desde(estado: 409, codigo: 'AP-CU158-02');
    await t.tap(find.text('Fraude o estafa'));
    await t.enterText(find.byType(TextField).last, 'pidió plata');
    await t.tap(botonDenunciar());
    await t.pumpAndSettle();
    expect(find.text('Ya denunciaste este mensaje.'), findsOneWidget);
    expect(find.text('pidió plata'), findsOneWidget);
  });

  testWidgets('visto global desde la lista: cambia y, si falla, queda igual', (
    t,
  ) async {
    telefono(t);
    await t.pumpWidget(montarChat(const PantallaDeMensajes(), api: api));
    await t.pumpAndSettle();
    await t.tap(find.byTooltip(TextosDelChat.ajustesDelChat));
    await t.pumpAndSettle();
    bool valor() => t.widget<Interruptor>(find.byType(Interruptor)).valor;
    expect(valor(), isTrue);
    await t.tap(find.text(TextosDelChat.vistoGlobal));
    await t.pumpAndSettle();
    expect(api.vistoGlobal, isTrue);
    expect(valor(), isFalse);
    api.falloGeneral = FalloDelChat.desde();
    await t.tap(find.text(TextosDelChat.vistoGlobal));
    await t.pumpAndSettle();
    expect(valor(), isFalse);
    expect(find.text(mensajeDelFallo(MotivoDelFallo.sinRed)), findsOneWidget);
  });
}
