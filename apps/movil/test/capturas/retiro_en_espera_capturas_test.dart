@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/billetera/pantalla_retirar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http_mock_adapter/http_mock_adapter.dart';

import '../comun.dart';
import '../comun_retiro.dart';
import 'ayudas_de_captura.dart';

/// CU-09 §5: el retiro en espera (AP-CU09-14) dice desde cuándo se puede, en tres anchos y dos temas. El servidor es un doble.
/// No son goldens de comparación: se escriben con `--update-goldens` para mirarlas y no se versionan.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e17-acceso-personas/evidencia/capturas';

void main() {
  setUpAll(cargarFuentesReales);

  for (final MapEntry(key: nombreTam, value: tam) in tamanosDeCaptura.entries) {
    for (final brillo in Brightness.values) {
      final tema = brillo == Brightness.dark ? 'oscuro' : 'claro';
      testWidgets('retiro-en-espera · $nombreTam · $tema', (t) async {
        final (:dio, :adaptador) = dioSimulado();
        conRetiroDisponible(adaptador);
        adaptador.onPost(
          '/sesiones/desafios',
          (s) => s.reply(422, {
            'codigo': 'AP-CU09-14',
            'mensaje': 'rechazo del doble',
            'trazaId': 'traza-de-prueba',
            'detalle': {'habilitadoDesde': '2026-12-28T13:05:00Z'},
          }),
        );
        await montarParaCaptura(
          t,
          const PantallaRetirar(
            cuentaId: '11111111-1111-4111-8111-111111111111',
          ),
          dio,
          brillo,
          tam,
        );
        await asentar(t);
        await llegarAlCodigo(t);
        await asentar(t);
        expect(find.textContaining('Vas a poder desde el'), findsOneWidget);
        await fotoDeCaptura(
          t,
          '$_salida/retiro-en-espera-$nombreTam-$tema.png',
          'retiro-en-espera',
        );
        await t.pumpWidget(const SizedBox());
      });
    }
  }
}
