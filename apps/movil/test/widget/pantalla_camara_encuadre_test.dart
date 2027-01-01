import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/capturas_del_expediente.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_camara.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/armazon_de_camara.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/cabecera_de_camara.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/consejos_para_la_foto.dart';
import 'package:aportaya_movil/pantallas/identidad/pasos_alta/guia_de_encuadre.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_captura.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cargar_fuentes_de_aplicacion.dart';
import 'pantalla_camara_de_respaldo_test.dart' show CamaraDePrueba;

/// La guía de encuadre y los textos no se pisan (visto en el emulador: el subtítulo
/// quedaba sobre la imagen de la cámara y el óvalo tapado arriba y abajo).
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  // pixel_6 (1080×2400 a 2,625) y un teléfono chico.
  const tamanos = {'pixel_6': Size(411.4, 914.3), 'chico': Size(320, 568)};

  for (final MapEntry(key: nombre, value: tamano) in tamanos.entries) {
    for (final brillo in Brightness.values) {
      for (final cara in [CaraDelCarril.anverso, CaraDelCarril.selfie]) {
        testWidgets('$nombre · ${brillo.name} · ${cara.name}', (tester) async {
          tester.view.physicalSize = tamano;
          tester.view.devicePixelRatio = 1;
          addTearDown(tester.view.reset);

          await tester.pumpWidget(
            ProviderScope(
              child: MaterialApp(
                theme: temaDesde(Tokens.claro, Brightness.light),
                darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
                themeMode: brillo == Brightness.light
                    ? ThemeMode.light
                    : ThemeMode.dark,
                home: PantallaDeCamara(cara: cara, camara: CamaraDePrueba()),
              ),
            ),
          );
          await tester.pumpAndSettle();

          final cabecera = tester.getRect(
            find.byKey(ArmazonDeCamara.claveCabecera),
          );
          final guia = tester.getRect(find.byType(GuiaDeEncuadre));
          final pie = tester.getRect(find.byKey(ArmazonDeCamara.clavePie));
          expect(guia.top, greaterThanOrEqualTo(cabecera.bottom));
          expect(guia.bottom, lessThanOrEqualTo(pie.top));
          expect(guia.height, greaterThan(tamano.height * 0.3));
          // El título, la pista y los consejos se leen enteros, sin desplazar.
          for (final texto in [
            find.text(pistaDeCaptura(cara)),
            find.byType(CabeceraDeCamara),
            find.byType(ConsejosParaLaFoto),
          ]) {
            expect(
              tester.getRect(texto).bottom,
              lessThanOrEqualTo(cabecera.bottom),
            );
          }
          expect(find.text(TextosDeCaptura.tomarFoto), findsOneWidget);
          expect(tester.takeException(), isNull);

          // Con los consejos abiertos tampoco se desborda.
          await tester.tap(find.text(TextosDeCaptura.consejosTitulo));
          await tester.pumpAndSettle();
          expect(tester.takeException(), isNull);
          expect(
            tester.getRect(find.byType(GuiaDeEncuadre)).top,
            greaterThanOrEqualTo(
              tester.getRect(find.byKey(ArmazonDeCamara.claveCabecera)).bottom,
            ),
          );
        });
      }
    }
  }
}
