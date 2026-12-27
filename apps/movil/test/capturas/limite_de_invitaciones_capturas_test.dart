@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/pasanaku/pantalla_invitar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import '../pasanaku/servidor_de_invitaciones.dart';
import 'ayudas_de_captura.dart';

/// Condición 307 (CU-69): la app cuando quien invita llegó a su tope de invitaciones por número.
/// Datos SINTÉTICOS; el servidor es un doble que contesta `AP-CU69-08`.
const _salida =
    '../../../../docs/trabajo/2026-12-26-s3-307-y-1147/evidencia/capturas';

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: nombre, value: tamano) in tamanosDeCaptura.entries) {
    for (final brillo in Brightness.values) {
      for (final escala in nombre == 'movil' ? [1.0, 2.0] : [1.0]) {
        final archivo = 'limite-$nombre-${brillo.name}-${escala.toInt()}x';
        testWidgets(archivo, (t) async {
          final (:dio, adaptador: _) = dioSimulado();
          dio.interceptors.add(
            ServidorDeInvitaciones(alInvitar: [(422, 'AP-CU69-08')]),
          );
          await montarParaCaptura(
            t,
            const PantallaInvitar(grupoId: ServidorDeInvitaciones.grupo),
            dio,
            brillo,
            tamano,
            escalaDeTexto: escala,
          );
          await t.pumpAndSettle();
          await t.enterText(find.byType(EditableText).at(1), 'Rosa');
          await invitarA(t, '70000002');
          await fotoDeCaptura(t, '$_salida/$archivo.png', archivo);
        });
      }
    }
  }
}
