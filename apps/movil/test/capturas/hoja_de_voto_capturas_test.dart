@Tags(['capturas'])
library;

import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:aportaya_movil/pantallas/pasanaku/dominio/votacion_del_traspaso.dart';
import 'package:aportaya_movil/pantallas/pasanaku/hoja_de_voto.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// CU-63 · la hoja de votar de quien pidió la votación: tres anchos, dos temas y letra al 200 %.
/// Se generan con `--update-goldens` en `.playwright/` (ignorado); no son goldens de comparación.
const _salida = '../../../../.playwright/movil/hoja-de-voto';

const _anchos = {
  '360': Size(360, 800),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: ancho, value: tam) in _anchos.entries) {
    for (final (brillo, tema) in [
      (Brightness.light, 'claro'),
      (Brightness.dark, 'oscuro'),
    ]) {
      for (final escala in [1.0, if (ancho == '360') 2.0]) {
        testWidgets('hoja de voto · $ancho · $tema · $escala', (t) async {
          await montarParaCaptura(
            t,
            Builder(
              builder: (c) => Scaffold(
                body: Center(
                  child: TextButton(
                    onPressed: () => HojaDeConfirmacion.mostrar<bool>(
                      c,
                      hoja: HojaDeVoto(
                        votacion: VotacionAbierta(
                          DateTime.utc(2026, 12, 30),
                          acuerdoId: 'a',
                          yaVote: false,
                          votarImpideCancelar: true,
                        ),
                      ),
                    ),
                    child: const Text('abrir'),
                  ),
                ),
              ),
            ),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: escala,
          );
          await t.tap(find.text('abrir'));
          await asentar(t);
          await t.ensureVisible(find.text('A favor'));
          await t.tap(find.text('A favor'));
          await asentar(t);
          await fotoDeCaptura(
            t,
            '$_salida/voto-$ancho-$tema-$escala.png',
            'hoja de voto $ancho $tema $escala',
          );
        });
      }
    }
  }
}
