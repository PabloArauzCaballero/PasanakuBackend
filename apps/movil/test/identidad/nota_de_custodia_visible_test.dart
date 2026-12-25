import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_sesion.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../capturas/ayudas_de_captura.dart';
import '../comun.dart';

/// UX-M-24 (H8.S2.M6 / H12.S3.M2): «el texto de custodia queda tapado por el pie a 360».
/// El ingreso es `CuerpoConPie` (pie fijo hasta 1,3×, dentro del scroll con más): el pie no tapa al
/// cuerpo. Esta prueba lo fija con geometría: al final del desplazamiento, la nota se ve
/// ENTERA por encima del borde superior del pie, a 360/768/1280, claro y oscuro, con el
/// texto al 100 %, al 130 % (el de las capturas) y al 200 %.
///
/// Además deja las capturas de evidencia (360/768/1280 × claro/oscuro, texto 130 %) en
/// `docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r8/capturas/`.
const _dir =
    '../../../../docs/trabajo/2026-12-01-ejec3-movil-ciclo/evidencia/r8/capturas';

const _tamanos = {
  '360': Size(360, 800),
  '768': Size(768, 1024),
  '1280': Size(1280, 900),
};

void main() {
  setUpAll(cargarFuentesReales);

  Future<void> alFinal(
    WidgetTester t,
    Size tam,
    Brightness brillo,
    double escala,
  ) async {
    final (:dio, adaptador: _) = dioSimulado();
    await montarParaCaptura(
      t,
      const PantallaDeSesion(),
      dio,
      brillo,
      tam,
      escalaDeTexto: escala,
    );
    // El logo de la banda se lee en diferido y cambia su alto: sin esperarlo, la primera captura
    // salía con la banda de 178 px o de 227 según quién llegaba antes.
    await precargarImagenesDeMarca(t);
    await t.pumpAndSettle();
    await t.drag(find.byType(Scrollable).first, const Offset(0, -4000));
    await t.pumpAndSettle();
  }

  void notaEnteraSobreElPie(WidgetTester t, String caso) {
    final nota = t.getRect(find.text(TextosIdentidad.sesionCustodia));
    final pie = t.getRect(find.byType(BarraDeAccion));
    expect(
      nota.bottom,
      lessThanOrEqualTo(pie.top),
      reason:
          '$caso: la nota termina en ${nota.bottom} y el pie empieza en ${pie.top}',
    );
    expect(nota.top, greaterThanOrEqualTo(0), reason: '$caso: la nota se ve');
  }

  for (final brillo in Brightness.values) {
    for (final MapEntry(key: ancho, value: tam) in _tamanos.entries) {
      for (final escala in [1.0, 1.3, 2.0]) {
        final caso = 'ingreso $ancho ${brillo.name} texto ${escala * 100}%';
        testWidgets('$caso: la nota de custodia no queda tapada por el pie', (
          t,
        ) async {
          await alFinal(t, tam, brillo, escala);
          notaEnteraSobreElPie(t, caso);
          expect(t.takeException(), isNull, reason: '$caso: sin desborde');
          if (escala == 1.3) {
            await fotoDeCaptura(
              t,
              '$_dir/ingreso-al-final-$ancho-${brillo.name}.png',
              caso,
            );
          }
        });
      }
    }
  }
}
