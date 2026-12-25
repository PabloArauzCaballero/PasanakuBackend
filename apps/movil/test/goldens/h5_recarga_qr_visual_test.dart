import 'package:aportaya_movil/pantallas/billetera/pantalla_qr_de_recarga.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H5.S3.M1 · la orden de recarga por QR en sus estados (esperando, acreditada, rechazada,
/// vencida), en 3 anchos × 2 temas. Generados en Linux (`pasanaku-flutter-linux:3.44.8`) y
/// revisados a ojo (`evidencia/h5s3m1-revision.md`). Contra el servidor simulado por contrato
/// (regla 65): datos SINTÉTICOS, el QR no es de ningún banco.
const _goldens = 'imagenes/h5_recarga_qr/';
const _cuenta = '11111111-1111-4111-8111-111111111111';
const _orden = 'fbc1eb07-437b-4eeb-88ba-f5ec3f3d09f2';

String _tema(Brightness b) => b == Brightness.light ? 'claro' : 'oscuro';

Future<void> _montar(
  WidgetTester tester, {
  required String estado,
  required Brightness brillo,
  required Size tamano,
  int minutos = 10,
}) async {
  tester.view.physicalSize = tamano;
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.reset);
  final (:dio, :adaptador) = dioSimulado();
  adaptador.onGet(
    '/billetera/recargas/$_orden',
    (s) => s.reply(200, {
      ...recargaConQrVigente(minutos: minutos),
      'ordenRecargaId': _orden,
      'estado': estado,
    }),
  );
  adaptador.onGet(
    '/billetera/$_cuenta/saldo',
    (s) => s.reply(
      200,
      ejemplo('nucleo-financiero', 'consultarSaldo', 'ok')['cuerpo'],
    ),
  );
  await tester.pumpWidget(
    conApp(
      const PantallaQrDeRecarga(cuentaId: _cuenta, ordenId: _orden),
      dio: dio,
      brillo: brillo,
      movimientoReducido: true,
    ),
  );
  await asentar(tester);
}

void main() {
  setUpAll(cargarFuentesDeAplicacion);
  final casos = <(String, String, int)>[
    ('esperando', 'PENDIENTE', 10),
    ('acreditada', 'ACREDITADA', 10),
    ('rechazada', 'RECHAZADA', 10),
    ('vencida', 'EXPIRADA', 10),
  ];
  for (final brillo in [Brightness.light, Brightness.dark]) {
    for (final (ancho, alto) in [(360, 740), (412, 915), (600, 960)]) {
      for (final (nombre, estado, minutos) in casos) {
        testWidgets('$nombre · ${_tema(brillo)} · $ancho dp', (tester) async {
          await _montar(
            tester,
            estado: estado,
            brillo: brillo,
            tamano: Size(ancho.toDouble(), alto.toDouble()),
            minutos: minutos,
          );
          expect(tester.takeException(), isNull);
          await expectLater(
            find.byType(PantallaQrDeRecarga),
            matchesGoldenFile('$_goldens$nombre-${_tema(brillo)}-$ancho.png'),
          );
        });
      }
    }
  }
}
