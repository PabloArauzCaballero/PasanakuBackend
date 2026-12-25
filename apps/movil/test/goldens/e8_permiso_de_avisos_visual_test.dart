import 'package:aportaya_movil/pantallas/identidad/dominio/permiso_de_avisos.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_permiso_de_avisos.dart';
import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

class _Permitido extends PermisoDeAvisosPropio {
  @override
  Future<PermisoDeAvisos> build() async => PermisoDeAvisos(
    otorgado: true,
    texto:
        'Quiero recibir en mi teléfono novedades y ofertas de AportaYa. '
        'Puedo dejar de recibirlas cuando quiera, desde esta misma pantalla. '
        'Los avisos de mi cuenta y de mi dinero no cambian.',
    versionTexto: '1',
  );
}

/// CU-181 · la pantalla del permiso con texto al 130 %, en tres anchos y dos temas.
void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final (ancho, alto) in [
    (360.0, 740.0),
    (412.0, 850.0),
    (600.0, 960.0),
  ]) {
    for (final brillo in Brightness.values) {
      final nombre = '${brillo.name}-${ancho.toInt()}';
      testWidgets('permiso de avisos · $nombre', (tester) async {
        tester.view.physicalSize = Size(ancho, alto);
        tester.view.devicePixelRatio = 1;
        tester.platformDispatcher.textScaleFactorTestValue = 1.3;
        addTearDown(tester.view.reset);
        addTearDown(tester.platformDispatcher.clearAllTestValues);
        await tester.pumpWidget(
          conApp(
            const PantallaPermisoDeAvisos(),
            dio: dioSimulado().dio,
            brillo: brillo,
            movimientoReducido: true,
            extra: [permisoDeAvisosProvider.overrideWith(_Permitido.new)],
          ),
        );
        await asentar(tester);
        expect(tester.takeException(), isNull);
        await expectLater(
          find.byType(PantallaPermisoDeAvisos),
          matchesGoldenFile('goldens/e8-permiso-de-avisos-$nombre.png'),
        );
      });
    }
  }
}
