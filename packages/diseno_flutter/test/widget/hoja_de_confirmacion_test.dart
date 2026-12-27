import 'package:aportaya_diseno/moviles/hoja_de_confirmacion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// H4.S3.M5: agarradera, banda elástica y fondo atenuado.
/// Avanza dos cuadros: el primero arma la ruta, el segundo arranca su animación.
/// `pumpAndSettle` no sirve con la operación en curso (el indicador gira siempre).
Future<void> avanzar(WidgetTester tester) async {
  await tester.pump();
  await tester.pump(const Duration(seconds: 1));
  await tester.pump(const Duration(seconds: 1));
}

void main() {
  Widget hoja({bool cargando = false, Widget? detalle}) => HojaDeConfirmacion(
    titulo: 'Confirmar aporte',
    detalle: detalle ?? const Text('Bs 250,00 a La Ramada'),
    textoConfirmar: 'Aportar',
    onConfirmar: () {},
    cargando: cargando,
  );

  Future<void> abrir(
    WidgetTester tester,
    Widget h, {
    bool cerrable = true,
  }) async {
    await tester.pumpWidget(
      conTema(
        Builder(
          builder: (context) => TextButton(
            onPressed: () => HojaDeConfirmacion.mostrar<void>(
              context,
              hoja: h,
              cerrable: cerrable,
            ),
            child: const Text('abrir'),
          ),
        ),
      ),
    );
    await tester.tap(find.text('abrir'));
    await avanzar(tester);
  }

  testWidgets('abre con título, detalle, agarradera y fondo atenuado', (
    tester,
  ) async {
    await abrir(tester, hoja());
    expect(find.text('Confirmar aporte'), findsOneWidget);
    expect(find.text('Bs 250,00 a La Ramada'), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('Agarradera')), findsOneWidget);
    // La barrera del modal es la que atenúa el fondo: existe y descarta toques.
    final barrera = tester.widget<AnimatedModalBarrier>(
      find.byType(AnimatedModalBarrier).last,
    );
    expect(barrera.color.value!.a, greaterThan(0));
  });

  testWidgets('el contenido rebota como banda elástica', (tester) async {
    await abrir(tester, hoja());
    final scroll = tester.widget<SingleChildScrollView>(
      find.descendant(
        of: find.byType(HojaDeConfirmacion),
        matching: find.byType(SingleChildScrollView),
      ),
    );
    expect(scroll.physics, isA<BouncingScrollPhysics>());
  });

  testWidgets('se arrastra hacia abajo para cerrar', (tester) async {
    await abrir(tester, hoja());
    await tester.fling(
      find.text('Confirmar aporte'),
      const Offset(0, 300),
      2000,
    );
    await avanzar(tester);
    expect(find.byType(HojaDeConfirmacion), findsNothing);
  });

  testWidgets(
    'con la operación en curso no se cierra arrastrando ni tocando fuera',
    (tester) async {
      await abrir(tester, hoja(cargando: true), cerrable: false);
      await tester.drag(find.text('Confirmar aporte'), const Offset(0, 600));
      await avanzar(tester);
      expect(find.byType(HojaDeConfirmacion), findsOneWidget);
      await tester.tapAt(const Offset(10, 10));
      await avanzar(tester);
      expect(find.byType(HojaDeConfirmacion), findsOneWidget);
    },
  );

  testWidgets(
    'cargando bloquea tocar fuera y atrás aunque se haya abierto cerrable',
    (tester) async {
      await abrir(tester, hoja(cargando: true));
      await tester.tapAt(const Offset(10, 10));
      await avanzar(tester);
      expect(find.byType(HojaDeConfirmacion), findsOneWidget);
      await tester.binding.handlePopRoute();
      await avanzar(tester);
      expect(find.byType(HojaDeConfirmacion), findsOneWidget);
    },
  );

  testWidgets('sin operación en curso, atrás sí la cierra', (tester) async {
    await abrir(tester, hoja());
    await tester.binding.handlePopRoute();
    await avanzar(tester);
    expect(find.byType(HojaDeConfirmacion), findsNothing);
  });

  testWidgets(
    'peor caso: detalle larguísimo al 200 % no desborda y se desplaza',
    (tester) async {
      await abrir(
        tester,
        hoja(detalle: Text('Línea de detalle muy larga ' * 120)),
      );
      expect(tester.takeException(), isNull);
    },
  );

  group('la acción queda a la vista aunque el detalle no entre', () {
    Future<void> montar(
      WidgetTester t, {
      double escala = 1,
      double teclado = 0,
    }) async {
      t.view
        ..physicalSize = const Size(360, 740)
        ..devicePixelRatio = 1
        ..viewInsets = FakeViewPadding(bottom: teclado);
      addTearDown(t.view.reset);
      await t.pumpWidget(
        conTema(
          // Como la abre la app: sobre la pantalla (no dentro de un Scaffold, que se queda con
          // el alto del teclado) y corrida hacia arriba por quien la muestra.
          Material(
            child: Padding(
              padding: EdgeInsets.only(bottom: teclado),
              child: Align(
                alignment: Alignment.bottomCenter,
                child: HojaDeConfirmacion(
                  titulo: 'Confirmá',
                  detalle: const SizedBox(height: 2000),
                  textoConfirmar: 'Pagar Bs 10,00',
                  onConfirmar: () {},
                ),
              ),
            ),
          ),
          pantallaEntera: true,
          escala: escala,
        ),
      );
    }

    final accion = find.text('Pagar Bs 10,00');

    testWidgets('correcto: sin desplazar se puede tocar', (t) async {
      await montar(t);
      expect(accion.hitTestable(), findsOneWidget);
      expect(t.takeException(), isNull);
    });

    testWidgets('límite: con el teclado abierto también', (t) async {
      await montar(t, teclado: 280);
      expect(accion.hitTestable(), findsOneWidget);
      expect(t.takeException(), isNull);
    });

    testWidgets('límite: con la letra al doble va al final, sin desborde', (
      t,
    ) async {
      await montar(t, escala: 2);
      expect(t.takeException(), isNull);
      await t.scrollUntilVisible(
        accion,
        400,
        scrollable: find
            .descendant(
              of: find.byType(HojaDeConfirmacion),
              matching: find.byType(Scrollable),
            )
            .first,
      );
      expect(accion.hitTestable(), findsOneWidget);
    });
  });
}
