@Tags(['capturas'])
library;

import 'package:aportaya_diseno/atomos/logo_aporteo.dart';
import 'package:aportaya_diseno/moviles/como_en_un_telefono.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_portada.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// Las dos pantallas que usan el logo, **antes** de que la imagen cargue y **después**: nada
/// puede moverse. NO son goldens: los PNG no se versionan, van como adjunto del PR.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e2-app-dinero/evidencia/capturas';

void main() {
  setUpAll(cargarFuentesReales);

  final pantallas = <(String, Widget, Finder)>[
    ('portada', const PantallaDePortada(), find.byType(LogoAporteo)),
    ('ingreso', const PantallaDeSesion(), find.byType(IsotipoAporteo)),
  ];
  for (final (nombre, pantalla, marca) in pantallas) {
    for (final MapEntry(key: ancho, value: tam) in tamanosDeCaptura.entries) {
      for (final brillo in Brightness.values) {
        final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
        testWidgets('logo $nombre $ancho $tema', (t) async {
          imageCache.clear();
          await montarParaCaptura(
            t,
            ComoEnUnTelefono(esWeb: true, child: pantalla),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: 1,
          );
          await t.pump(const Duration(seconds: 2));
          Future<void> foto(String momento) => expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile(
              '$_salida/logo-$nombre-$ancho-$tema-$momento.png',
            ),
          );
          final antes = t.getRect(marca);
          await foto('1-sin-cargar');
          await precargarImagenesDeMarca(t);
          await t.pump();
          expect(t.getRect(marca), antes);
          await foto('2-cargada');
          expect(t.takeException(), isNull);
        });
      }
    }
  }
}
