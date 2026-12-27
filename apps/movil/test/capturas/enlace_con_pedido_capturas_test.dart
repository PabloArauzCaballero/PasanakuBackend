@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/pasanaku/pantalla_unirse_al_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// Condición 288: quien abre el enlace de un grupo al que ya le pidió unirse. Datos SINTÉTICOS.
const _salida =
    '../../../../docs/trabajo/2026-12-27-cierre-dinero/evidencia/capturas';
final _codigo = 'c6900000-0000-4000-8000-0000000000e2.${'ab' * 32}';

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: nombre, value: tamano) in tamanosDeCaptura.entries) {
    for (final brillo in Brightness.values) {
      for (final escala in nombre == 'movil' ? [1.0, 2.0] : [1.0]) {
        final archivo = 'ya-pediste-$nombre-${brillo.name}-${escala.toInt()}x';
        testWidgets(archivo, (t) async {
          final (:dio, :adaptador) = dioSimulado();
          adaptador.onPost(
            '/grupos/enlace-del-grupo/consultar',
            (s) => s.reply(200, {
              'grupoId': 'c6900000-0000-4000-8000-0000000000e1',
              'nombre': 'Pasanaku del barrio',
              'montoAporte': '500.00',
              'moneda': 'BOB',
              'periodicidad': 'MENSUAL',
              'cuposLibres': 2,
              'expiraEn': '2027-01-10T12:00:00Z',
              'yaPediste': true,
            }),
            data: Matchers.any,
          );
          await montarParaCaptura(
            t,
            PantallaUnirseAlGrupo(codigo: _codigo),
            dio,
            brillo,
            tamano,
            escalaDeTexto: escala,
          );
          await t.pumpAndSettle();
          await fotoDeCaptura(t, '$_salida/$archivo.png', archivo);
        });
      }
    }
  }
}
