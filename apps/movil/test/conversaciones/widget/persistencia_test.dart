import 'package:aportaya_movil/pantallas/conversaciones/composicion_del_hilo.dart';
import 'package:aportaya_movil/pantallas/conversaciones/dominio/api_de_conversaciones.dart';
import 'package:aportaya_movil/pantallas/conversaciones/pantalla_de_conversacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../apoyo/api_falsa.dart';
import '../apoyo/montar.dart';
import '../apoyo/sinteticos.dart';

/// Revisión R0 de #640, hallazgo 4 (reproducción R0-D): salir del hilo y volver
/// no pierde ni el envío fallido ni el borrador (regla 95.3.3).
void main() {
  testWidgets('el envío con 409 y el borrador siguen al volver al hilo', (
    t,
  ) async {
    final api = ApiFalsa()..conversacion = conversacionCon();
    api.respuestasDeEnvio.add(
      FalloDelChat.desde(estado: 409, codigo: 'AP-CU152-01'),
    );
    final visible = ValueNotifier(true);
    addTearDown(visible.dispose);
    telefono(t);
    await t.pumpWidget(
      montarChat(
        ValueListenableBuilder<bool>(
          valueListenable: visible,
          builder: (_, v, _) => v
              ? const PantallaDeConversacion(
                  conversacionId: conversacionSintetica,
                  composicion: ComposicionDelHilo(
                    conversacionId: conversacionSintetica,
                  ),
                )
              : const Scaffold(body: Text('otra pantalla')),
        ),
        api: api,
      ),
    );
    await t.pumpAndSettle();

    final campo = find.widgetWithText(TextField, 'Mensaje');
    await t.enterText(campo, 'lo mío');
    await t.pump();
    await t.tap(find.byTooltip('Enviar mensaje'));
    await t.pumpAndSettle();
    expect(find.text('No se envió'), findsOneWidget);
    await t.enterText(campo, 'a medio escribir');
    await t.pump();

    visible.value = false;
    await t.pumpAndSettle();
    expect(find.text('otra pantalla'), findsOneWidget);
    visible.value = true;
    await t.pumpAndSettle();

    expect(find.text('lo mío'), findsOneWidget);
    expect(find.text('No se envió'), findsOneWidget);
    expect(find.text('a medio escribir'), findsOneWidget);
  });
}
