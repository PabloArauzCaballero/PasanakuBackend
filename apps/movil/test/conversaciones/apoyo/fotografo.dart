import 'package:aportaya_diseno/organismos/chat/boton_de_microfono.dart';
import 'package:aportaya_movil/pantallas/conversaciones/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'escenas.dart';
import 'montar.dart';

/// Las cuatro vistas que pide el DoD de L3 (lista, conversación con los 6 tipos,
/// grabando, mapa), listas para `matchesGoldenFile`.
enum Vista { lista, conversacion, grabando, mapa }

Future<void> montarVista(
  WidgetTester t,
  Vista v, {
  required Size tamano,
  required Brightness brillo,
}) async {
  t.view.physicalSize = tamano;
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  final pantalla = switch (v) {
    Vista.lista => escenaLista(),
    Vista.mapa => escenaMapa(),
    _ => escenaConversacion(),
  };
  await t.pumpWidget(
    montarChat(
      pantalla,
      api: apiDeEscena(),
      brillo: brillo,
      extra: dispositivosDeEscena(),
    ),
  );
  await t.pumpAndSettle();
  // En pruebas las imágenes no se decodifican solas: se precargan fuera del reloj
  // falso para que la foto se vea en la captura.
  await t.runAsync(() async {
    for (final e in find.byType(Image).evaluate()) {
      await precacheImage((e.widget as Image).image, e);
    }
  });
  await t.pumpAndSettle();
  if (v == Vista.grabando) {
    await t.tap(find.byType(BotonDeMicrofono));
    await t.pumpAndSettle();
  }
  if (v == Vista.mapa) {
    await t.tap(find.text(TextosDelChat.miUbicacion));
    await t.pumpAndSettle();
  }
}
