@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/identidad/pantalla_mis_datos.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_pedir_derecho.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun_mis_datos.dart';
import 'ayudas_de_captura.dart';

/// Capturas de «Mis datos» (CU-07) en tres anchos y dos temas. NO son goldens: los PNG no se
/// versionan, van como adjunto del PR. El servidor es un DOBLE; los datos son SINTÉTICOS.
const _salida = '../../../../.playwright/movil/mis-datos';

void main() {
  setUpAll(cargarFuentesReales);

  for (final MapEntry(key: tam, value: medida) in tamanosDeCaptura.entries) {
    for (final brillo in Brightness.values) {
      for (final estado in [
        'lista',
        'vacio',
        'error',
        'formulario',
        'borrar',
      ]) {
        testWidgets('mis datos $estado $tam ${brillo.name}', (t) async {
          final servidor = servidorDeMisDatos(
            pedidos: estado == 'lista' ? null : const [],
          )..caido = estado == 'error';
          final formulario = estado == 'formulario' || estado == 'borrar';
          await montarParaCaptura(
            t,
            formulario
                ? const PantallaDePedirDerecho()
                : const PantallaDeMisDatos(),
            servidor.dio,
            brillo,
            medida,
          );
          await t.pumpAndSettle();
          if (estado == 'borrar') {
            await t.tap(find.text('Borrar mis datos'));
            await t.pumpAndSettle();
          }
          if (estado == 'formulario') {
            await t.ensureVisible(find.text('Enviar pedido'));
            await t.pumpAndSettle();
            await t.tap(find.text('Enviar pedido'));
            await t.pumpAndSettle();
          }
          await fotoDeCaptura(
            t,
            '$_salida/$estado.$tam.${brillo.name}.png',
            estado,
          );
        });
      }
    }
  }
}
