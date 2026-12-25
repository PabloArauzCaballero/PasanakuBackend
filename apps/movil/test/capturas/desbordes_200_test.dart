@Tags(['capturas'])
library;

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import 'ayudas_de_captura.dart';
import 'rediseno/adaptador_por_contrato.dart';
import 'rediseno/inventario.dart';
import 'rediseno/matriz.dart';

/// UX-M-14 (H12.S3.M10, EJEC-3z2): un barrido de todas las rutas a 360 × 200 % halló
/// tres cuerpos sin desplazamiento que desbordaban (tour 174 px, transparencia y
/// reclamo 124 px). Con el texto al 200 % se abren sin desborde a 360/768/1280, claro
/// y oscuro, y al final del desplazamiento siguen sin desborde. Ejemplo `ok` del
/// contrato (sintético). Capturas en `evidencia/r9/capturas/`.
const _dir =
    '../../../../docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r9/capturas';

const _tamanos = {
  '360': Size(360, 800),
  '768': Size(768, 1024),
  '1280': Size(1280, 900),
};

void main() {
  setUpAll(cargarFuentesReales);

  for (final nombre in ['tour', 'transparencia', 'reclamo-nuevo']) {
    final p = pantallasDeCaptura.firstWhere((p) => p.nombre == nombre);
    for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
      for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
        final caso = '$nombre $ancho $tema texto 200 %';
        testWidgets('$caso: sin desborde', (t) async {
          t.platformDispatcher.textScaleFactorTestValue = 2;
          addTearDown(t.platformDispatcher.clearAllTestValues);
          final (_, salir) = await montarRuta(
            t,
            p,
            EstadoDeCaptura.datos,
            tam,
            brillo,
          );
          // `salir` se traga las excepciones: se toman antes.
          expect(t.takeException(), isNull, reason: '$caso: al abrir');
          await t.drag(find.byType(Scrollable).last, const Offset(0, -4000));
          await t.pumpAndSettle();
          expect(t.takeException(), isNull, reason: '$caso: al final');
          await fotoDeCaptura(t, '$_dir/$nombre-$ancho-$tema-200.png', caso);
          await salir();
        });
      }
    }
  }
}
