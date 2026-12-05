import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../conversaciones/apoyo/fotografo.dart';
import '../cargar_fuentes_de_aplicacion.dart';

/// Goldens Linux del chat del cliente (MKT Ola 3 · L3): 360×800, claro y oscuro.
/// Datos sintéticos; backend y hardware con dobles declarados (regla 65).
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final v in [Vista.lista, Vista.conversacion]) {
    for (final (tema, brillo) in [
      ('claro', Brightness.light),
      ('oscuro', Brightness.dark),
    ]) {
      testWidgets('${v.name} · $tema', (t) async {
        await montarVista(t, v, tamano: const Size(360, 800), brillo: brillo);
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('imagenes/${v.name}_$tema.png'),
        );
      });
    }
  }
}
