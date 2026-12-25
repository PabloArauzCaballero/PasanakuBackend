import 'package:aportaya_diseno/atomos/interruptor.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/permiso_de_avisos.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_permiso_de_avisos.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_del_permiso_de_avisos.dart';
import 'package:aportaya_cliente_identidad/aportaya_cliente_identidad.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

PermisoDeAvisos _permiso({required bool otorgado}) => PermisoDeAvisos(
  otorgado: otorgado,
  texto:
      'Quiero recibir en mi teléfono novedades y ofertas de AportaYa. '
      'Puedo dejar de recibirlas cuando quiera, desde esta misma pantalla. '
      'Los avisos de mi cuenta y de mi dinero no cambian.',
  versionTexto: '1',
);

class _Permitido extends PermisoDeAvisosPropio {
  @override
  Future<PermisoDeAvisos> build() async => _permiso(otorgado: true);
}

/// Como lo ve la persona la primera vez. Si toca, el servidor no contesta.
class _Apagado extends PermisoDeAvisosPropio {
  @override
  Future<PermisoDeAvisos> build() async => _permiso(otorgado: false);
}

class _SinConexion implements HttpClientAdapter {
  @override
  Future<ResponseBody> fetch(RequestOptions o, _, _) =>
      throw DioException.connectionError(requestOptions: o, reason: 'doble');

  @override
  void close({bool force = false}) {}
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

      Future<void> mostrar(
        WidgetTester tester,
        PermisoDeAvisosPropio Function() permiso, {
        String archivo = '',
        bool tocar = false,
      }) async {
        tester.view.physicalSize = Size(ancho, alto);
        tester.view.devicePixelRatio = 1;
        tester.platformDispatcher.textScaleFactorTestValue = 1.3;
        addTearDown(tester.view.reset);
        addTearDown(tester.platformDispatcher.clearAllTestValues);
        await tester.pumpWidget(
          conApp(
            const PantallaPermisoDeAvisos(),
            dio: dioSimulado().dio..httpClientAdapter = _SinConexion(),
            brillo: brillo,
            movimientoReducido: true,
            extra: [permisoDeAvisosProvider.overrideWith(permiso)],
          ),
        );
        await asentar(tester);
        if (tocar) {
          await tester.tap(find.byType(Interruptor));
          await asentar(tester);
          expect(find.text(TextosDelPermisoDeAvisos.sinGuardar), findsOne);
        }
        expect(tester.takeException(), isNull);
        await expectLater(
          find.byType(PantallaPermisoDeAvisos),
          matchesGoldenFile(
            'goldens/e8-permiso-de-avisos-$archivo$nombre.png',
          ),
        );
      }

      testWidgets(
        'permiso de avisos · $nombre',
        (tester) => mostrar(tester, _Permitido.new),
      );
      testWidgets(
        'permiso apagado, como la primera vez · $nombre',
        (tester) => mostrar(tester, _Apagado.new, archivo: 'apagado-'),
      );
      testWidgets(
        'no se pudo guardar · $nombre',
        (tester) => mostrar(
          tester,
          _Apagado.new,
          archivo: 'sin-guardar-',
          tocar: true,
        ),
      );
    }
  }
}
