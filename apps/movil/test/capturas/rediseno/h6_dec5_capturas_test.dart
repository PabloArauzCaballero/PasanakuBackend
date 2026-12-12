@Tags(['capturas'])
library;

import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_crear_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../ayudas_de_captura.dart';

/// Evidencia visual de la sesión dec5 (2026-12-10): H6.S2.M3 «Crear grupo» como asistente de
/// tres pasos. Tres anchos, dos temas, los tres pasos y el rechazo que lleva al paso del
/// campo. Se generan con `--update-goldens`; no son goldens de comparación. Datos sintéticos.
const _salida =
    '../../../../../docs/trabajo/2026-12-10-dec5-rediseno/evidencia/capturas';

const _anchos = {
  '360': Size(360, 800),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

Future<void> _siguiente(WidgetTester t) async {
  await t.tap(find.widgetWithText(Boton, 'Continuar'));
  await asentar(t);
}

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: ancho, value: tam) in _anchos.entries) {
    for (final (brillo, tema) in [
      (Brightness.light, 'claro'),
      (Brightness.dark, 'oscuro'),
    ]) {
      for (final paso in [1, 2, 3]) {
        testWidgets('crear grupo · paso $paso · $ancho · $tema', (t) async {
          await montarParaCaptura(
            t,
            const PantallaCrearGrupo(),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: 1.0,
          );
          await asentar(t);
          final campos = find.byType(EditableText);
          await t.enterText(campos.at(0), 'Ahorro de la oficina');
          await t.enterText(campos.at(1), '250,00');
          await t.pump();
          for (var i = 1; i < paso; i += 1) {
            await _siguiente(t);
          }
          await fotoDeCaptura(
            t,
            '$_salida/crear-grupo-paso$paso-$ancho-$tema.png',
            'crear grupo paso $paso $ancho $tema',
          );
        });
      }
    }
  }
}
