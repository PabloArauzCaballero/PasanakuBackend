import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_movil/dominio/errores.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

/// H7.S1.M2 · el estado de error en tres casos reales del catálogo, en claro y oscuro y en
/// tres anchos: caída del servicio (503 con referencia), regla de negocio (saldo insuficiente)
/// y sin conexión. Cada captura se mira buscando tres cosas: qué pasó, qué hacer y la
/// referencia citable. Línea base hecha en Linux.
final _casos = <String, Object Function()>{
  'servicio': () => ErrorDeApi(
    codigo: 'AP-DESCONOCIDO',
    trazaId: 'h7-traza-503',
    estado: 503,
  ),
  'saldo': () =>
      ErrorDeApi(codigo: 'AP-CU21-03', trazaId: 'h7-traza-422', estado: 422),
  'sinconexion': ErrorDeRed.new,
};

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  for (final ancho in [360, 412, 600]) {
    for (final brillo in Brightness.values) {
      for (final MapEntry(key: caso, value: crear) in _casos.entries) {
        final tema = brillo == Brightness.light ? 'claro' : 'oscuro';
        testWidgets('error · $caso · $tema · $ancho dp', (t) async {
          t.view.physicalSize = Size(ancho.toDouble(), 560);
          t.view.devicePixelRatio = 1;
          final (:dio, adaptador: _) = dioSimulado();
          addTearDown(t.view.reset);
          await t.pumpWidget(
            conApp(
              Scaffold(
                body: Center(
                  child: EstadoError(error: crear(), reintentar: () {}),
                ),
              ),
              dio: dio,
              brillo: brillo,
              movimientoReducido: true,
            ),
          );
          await asentar(t);
          // Qué hacer: siempre hay un botón para reintentar.
          expect(find.text('Volver a intentar'), findsOneWidget);
          final conTraza = caso != 'sinconexion';
          expect(
            find.textContaining('Referencia'),
            conTraza ? findsOneWidget : findsNothing,
          );
          await expectLater(
            find.byType(Scaffold),
            matchesGoldenFile('imagenes/h7_error_${caso}_${tema}_$ancho.png'),
          );
        });
      }
    }
  }
}
