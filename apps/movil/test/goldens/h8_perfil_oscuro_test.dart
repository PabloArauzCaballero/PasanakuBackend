import 'package:aportaya_movil/pantallas/identidad/pantalla_perfil.dart';
import 'package:aportaya_movil/pantallas/identidad/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'cargar_fuentes_de_aplicacion.dart';

void main() {
  setUpAll(cargarFuentesDeAplicacion);

  testWidgets('perfil oscuro · 360 px · texto 130 %', (tester) async {
    tester.view.physicalSize = const Size(360, 740);
    tester.view.devicePixelRatio = 1;
    tester.platformDispatcher.textScaleFactorTestValue = 1.3;
    addTearDown(tester.view.reset);
    addTearDown(tester.platformDispatcher.clearAllTestValues);

    final (:dio, :adaptador) = dioSimulado();
    adaptador.onGet(
      '/usuarios/yo/perfil',
      (s) => s.reply(200, {'correo': 'rosa@example.com'}),
    );
    await tester.pumpWidget(
      conApp(const PantallaDePerfil(), dio: dio, brillo: Brightness.dark),
    );
    await asentar(tester);

    final contexto = tester.element(find.byType(Scaffold).first);
    expect(Theme.of(contexto).brightness, Brightness.dark);
    expect(MediaQuery.textScalerOf(contexto).scale(10), closeTo(13, 0.001));
    expect(find.text(TextosIdentidad.tituloPerfil), findsOneWidget);
    expect(find.text('Correo'), findsOneWidget);
    // Con la foto de perfil (#236) «Cerrar sesión» quedó debajo del pliegue a 360 px y
    // 130 %: la lista no la construye hasta desplazarse. Se busca desplazando y se
    // vuelve arriba para la captura.
    final lista = find
        .descendant(
          of: find.byType(PantallaDePerfil),
          matching: find.byType(Scrollable),
        )
        .first;
    await tester.scrollUntilVisible(
      find.text(TextosIdentidad.cerrarSesion),
      200,
      scrollable: lista,
    );
    expect(find.text(TextosIdentidad.cerrarSesion), findsOneWidget);
    await tester.drag(lista, const Offset(0, 4000));
    await asentar(tester);
    expect(tester.takeException(), isNull);
    await expectLater(
      find.byType(PantallaDePerfil),
      matchesGoldenFile(
        '../../../../docs/trabajo/2026-10-11-alta-atlas-sesion-premium/'
        'evidencia/h8-perfil-oscuro-360-130.png',
      ),
    );
  });
}
