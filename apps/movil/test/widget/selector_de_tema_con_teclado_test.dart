import 'package:aportaya_diseno/atomos/fila_de_seleccion.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/soporte/selector_de_tema.dart';
import 'package:aportaya_movil/pantallas/soporte/textos.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// H3.S3.M3 (alta-atlas): el selector real de soporte deja filas visibles sobre el teclado.
void main() {
  testWidgets('el selector de tema de ayuda conserva filas sobre el teclado', (
    tester,
  ) async {
    tester.view.physicalSize = const Size(360, 640);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    String? elegido = 'sin elegir';
    await tester.pumpWidget(
      MaterialApp(
        theme: temaDesde(Tokens.claro, Brightness.light),
        home: Scaffold(
          body: StatefulBuilder(
            builder: (context, setState) => SelectorDeTemaDeAyuda(
              categorias: const ['Pagos', 'Cuenta', 'Grupos', 'Seguridad'],
              valor: null,
              onChanged: (v) => setState(() => elegido = v),
            ),
          ),
        ),
      ),
    );
    await tester.tap(find.text(TextosSoporte.todosLosTemas));
    await tester.pumpAndSettle();

    tester.view.viewInsets = const FakeViewPadding(bottom: 300);
    await tester.pumpAndSettle();

    final bordeTeclado = tester.view.physicalSize.height - 300;
    final visibles = tester
        .widgetList<FilaDeSeleccion>(find.byType(FilaDeSeleccion))
        .where((f) {
          final r = tester.getRect(find.byWidget(f));
          return r.top >= 0 && r.bottom <= bordeTeclado;
        });
    expect(visibles.length, greaterThanOrEqualTo(2));

    await tester.tap(find.byType(FilaDeSeleccion).at(1));
    await tester.pumpAndSettle();
    expect(elegido, 'Pagos');
    expect(tester.takeException(), isNull);
  });
}
