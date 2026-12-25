import 'package:aportaya_movil/pantallas/billetera/pantalla_de_saldo.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_mis_grupos.dart';
import 'package:aportaya_movil/pantallas/soporte/pantalla_centro_de_ayuda.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

const _cuenta = '11111111-1111-4111-8111-111111111111';

/// H5.S2.M9: «prueba de diez segundos» en cada pantalla raíz. Pasado el asentamiento de la
/// entrada, **nada se mueve solo**: ningún cuadro queda programado. Las dos excepciones
/// permitidas (el esqueleto de carga y el turno actual) no están en estos estados: acá la
/// pantalla ya cargó o ya falló. Una pantalla con un shimmer, un latido o un loop olvidado
/// deja cuadros programados y esta prueba la nombra.
void main() {
  final pantallas = <String, Widget>{
    'Inicio': const PantallaDeSaldo(cuentaId: _cuenta),
    'Grupos': const PantallaMisGrupos(),
    'Perfil': const PantallaDePerfil(),
    'Ayuda': const PantallaCentroDeAyuda(),
  };

  for (final MapEntry(key: nombre, value: pantalla) in pantallas.entries) {
    for (final brillo in Brightness.values) {
      testWidgets('correcto: $nombre ${brillo.name} queda quieta 10 s', (
        t,
      ) async {
        t.view.physicalSize = const Size(412, 915);
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        final (:dio, :adaptador) = dioSimulado();
        adaptador.onGet(
          '/billetera/$_cuenta/saldo',
          (s) => s.reply(
            200,
            ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
          ),
        );
        await t.pumpWidget(conApp(pantalla, dio: dio, brillo: brillo));
        await asentar(t);
        // Diez segundos de reloj de prueba, de a un segundo.
        for (var s = 0; s < 10; s++) {
          await t.pump(const Duration(seconds: 1));
        }
        expect(
          t.binding.hasScheduledFrame,
          isFalse,
          reason: '$nombre dejó un cuadro programado: algo se mueve solo',
        );
        expect(t.takeException(), isNull);
      });
    }
  }

  testWidgets('inválido: una pantalla con un loop se delata a sí misma', (
    t,
  ) async {
    await t.pumpWidget(
      const MaterialApp(home: Scaffold(body: CircularProgressIndicator())),
    );
    await t.pump(const Duration(seconds: 1));
    expect(t.binding.hasScheduledFrame, isTrue);
  });
}
