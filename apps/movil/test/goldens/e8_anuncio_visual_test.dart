import 'package:aportaya_movil/pantallas/anuncios/anuncio_del_lugar.dart';
import 'package:aportaya_movil/pantallas/anuncios/textos.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../anuncios/doble_del_gateway.dart';
import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// CU-113 · el anuncio al pie de «Mis grupos», con texto al 130 %, en tres anchos y dos temas.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final (ancho, alto) in [
    (360.0, 740.0),
    (412.0, 850.0),
    (600.0, 960.0),
  ]) {
    for (final brillo in Brightness.values) {
      for (final conFoto in [true, false]) {
        final nombre =
            '${conFoto ? '' : 'sin-foto-'}${brillo.name}-${ancho.toInt()}';
        testWidgets('anuncio · $nombre', (tester) async {
          tester.view.physicalSize = Size(ancho, alto);
          tester.view.devicePixelRatio = 1;
          tester.platformDispatcher.textScaleFactorTestValue = 1.3;
          addTearDown(tester.view.reset);
          addTearDown(tester.platformDispatcher.clearAllTestValues);
          final foto = conFoto ? await tester.runAsync(fotoSintetica) : null;
          await tester.pumpWidget(
            conApp(
              const PantallaMisGrupos(),
              dio: dioSimulado().dio
                ..httpClientAdapter = GatewayDeAnuncios(
                  anuncio: anuncioSintetico(conTienda: conFoto),
                  imagen: foto,
                ),
              brillo: brillo,
              movimientoReducido: true,
            ),
          );
          await asentar(tester);
          Future<void> alFinal() async {
            await tester.drag(
              find.byType(Scrollable).first,
              const Offset(0, -2000),
            );
            await asentar(tester);
          }

          await alFinal();
          await alFinal();
          if (conFoto) {
            await tester.runAsync(
              () => precacheImage(
                tester.widget<Image>(find.byType(Image).last).image,
                tester.element(find.byType(AnuncioDelLugar)),
              ),
            );
          }
          await tester.pump(const Duration(seconds: 1));
          expect(find.text(TextosDeAnuncios.marca), findsOne);
          expect(tester.takeException(), isNull);
          await expectLater(
            find.byType(PantallaMisGrupos),
            matchesGoldenFile('goldens/e8-anuncio-$nombre.png'),
          );
        });
      }
    }
  }
}
