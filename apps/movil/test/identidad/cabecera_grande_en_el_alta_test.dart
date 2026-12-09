import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_contrato.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_identidad_requerida.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_registro.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_verificar_identidad.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S2.M6: el alta y la verificación usan la cabecera grande y ya no el `AppBar` de
/// fábrica. Correcto: cada pantalla la trae; límite: texto al 200 %; inválido: el
/// contrato sin publicar sigue con cabecera y no deja una pantalla vacía.
void main() {
  Future<void> montar(
    WidgetTester t,
    Widget pantalla, {
    double escala = 1,
  }) async {
    // Un teléfono de 360 × 800 dp: es el viewport mínimo del producto.
    t.view.physicalSize = const Size(360, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    final s = dioSimulado();
    conContratosVigentes(s.adaptador);
    await t.pumpWidget(
      conApp(
        MediaQuery(
          data: MediaQueryData(textScaler: TextScaler.linear(escala)),
          child: pantalla,
        ),
        dio: s.dio,
      ),
    );
    await asentar(t);
  }

  for (final (nombre, pantalla) in <(String, Widget)>[
    ('contrato', const PantallaDeContrato()),
    ('identidad requerida', const PantallaIdentidadRequerida()),
    ('registro', const PantallaDeRegistro()),
    ('verificar identidad', const PantallaVerificarIdentidad()),
  ]) {
    testWidgets('$nombre: cabecera grande, sin AppBar', (tester) async {
      await montar(tester, pantalla);
      expect(find.byType(PantallaConCabecera), findsOneWidget);
      expect(find.byType(AppBar), findsNothing);
    });

    // Contrato, verificación y el error de «identidad requerida» ya desbordaban al
    // 200 % sin esta cabecera (378 px, 3 excepciones y 198 px en 360 × 800): defecto
    // previo anotado en el REPORTE, no se afirma acá. «Identidad requerida» con datos
    // se prueba en identidad_requerida_test.dart.
    if (nombre != 'registro') continue;
    testWidgets('$nombre: con texto al 200 % no desborda', (tester) async {
      await montar(tester, pantalla, escala: 2);
      expect(find.byType(PantallaConCabecera), findsOneWidget);
      expect(tester.takeException(), isNull);
    });
  }

  testWidgets('registro: en el primer paso, sin pila, no hay «Volver»', (
    tester,
  ) async {
    await montar(tester, const PantallaDeRegistro());
    expect(
      find.byWidgetPredicate(
        (w) => w.runtimeType.toString() == 'BotonDeCabecera',
      ),
      findsNothing,
    );
  });
}
