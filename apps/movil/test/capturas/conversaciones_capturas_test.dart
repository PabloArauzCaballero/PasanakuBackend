@Tags(['capturas'])
library;

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../goldens/cargar_fuentes_de_aplicacion.dart';
import '../conversaciones/apoyo/fotografo.dart';

/// Capturas de evidencia (regla 95.7). Viven en test/capturas (fuera de la suite
/// de test/conversaciones) porque los PNG no se versionan (.gitignore): se
/// generan con --update-goldens. Revisión R0 de #640, hallazgo 1.
/// 3 viewports × 2 temas × 4 vistas, en la carpeta de evidencia del lote.
const _destino =
    '../../../../docs/trabajo/2026-12-05-marketplace-socios/OLA-3/L3/evidencia/capturas/';

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final (nombre, tamano) in [
    ('360x800', const Size(360, 800)),
    ('768x1024', const Size(768, 1024)),
    ('1280x800', const Size(1280, 800)),
  ]) {
    for (final (tema, brillo) in [
      ('claro', Brightness.light),
      ('oscuro', Brightness.dark),
    ]) {
      for (final v in Vista.values) {
        testWidgets('${v.name} · $nombre · $tema', (t) async {
          await montarVista(t, v, tamano: tamano, brillo: brillo);
          expect(t.takeException(), isNull);
          await expectLater(
            find.byType(MaterialApp),
            matchesGoldenFile('$_destino${v.name}_${nombre}_$tema.png'),
          );
        });
      }
    }
  }
}
