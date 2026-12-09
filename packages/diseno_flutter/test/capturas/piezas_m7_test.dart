import 'package:aportaya_diseno/moleculas/pestanas.dart';
import 'package:aportaya_diseno/moleculas/riel_de_turnos.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'catalogo_capturas_test.dart' show cargarFuentesReales;

/// H4.S2.M7: Pestañas, riel de turnos y panel, que el catálogo corta por alto, con
/// fuentes reales, en claro y oscuro, a 360 dp. Para mirar, no para comparar.
/// `flutter test test/capturas/piezas_m7_test.dart --update-goldens`
const _salida =
    '../../../../docs/trabajo/2026-10-21-rediseno-bancario/evidencia/componentes/despues';

void main() {
  setUpAll(cargarFuentesReales);
  for (final (tema, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('pestañas, riel y panel · $tema', (t) async {
      t.view.physicalSize = const Size(360, 520);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      await t.pumpWidget(
        conTema(
          Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Pestanas(
                titulos: const ['Todos', 'Entradas', 'Salidas'],
                actual: 1,
                onChanged: (_) {},
              ),
              const SizedBox(height: Espacio.s5),
              const RielDeTurnos(total: 12, actual: 4, mio: 7),
              const SizedBox(height: Espacio.s5),
              const TituloDeSeccion(titulo: 'Panel', accion: 'Ver todo'),
              const Panel(hijo: Text('Un panel apoyado en el fondo')),
              const SizedBox(height: Espacio.s4),
              const Panel(destacado: true, hijo: Text('Un panel destacado')),
            ],
          ),
          brillo: brillo,
        ),
      );
      await t.pump(const Duration(seconds: 1));
      await expectLater(
        find.byType(MaterialApp),
        matchesGoldenFile('$_salida/piezas_m7__$tema.png'),
      );
    });
  }
}
