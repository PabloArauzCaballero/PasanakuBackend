import 'package:aportaya_diseno/moviles/mostrar_hoja_de_marca.dart';
import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

Future<void> _montar(WidgetTester t, {bool reducido = false}) async {
  t.view.physicalSize = const Size(400, 800);
  t.view.devicePixelRatio = 1;
  addTearDown(t.view.reset);
  await t.pumpWidget(
    MaterialApp(
      theme: temaDesde(Tokens.claro, Brightness.light),
      builder: (context, child) => MediaQuery(
        data: MediaQuery.of(context).copyWith(disableAnimations: reducido),
        child: child!,
      ),
      home: Builder(
        builder: (context) => Scaffold(
          body: Center(
            child: TextButton(
              onPressed: () => mostrarHojaDeMarca<String>(
                context,
                builder: (_) => const SizedBox(
                  height: 300,
                  child: Center(child: Text('contenido de la hoja')),
                ),
              ),
              child: const Text('abrir'),
            ),
          ),
        ),
      ),
    ),
  );
}

double _arriba(WidgetTester t) => t.getTopLeft(find.byType(BottomSheet)).dy;

/// Donde queda la hoja abierta: 800 de alto menos 300 de contenido menos el asa del tema (48, medida).
const _sitio = 800 - 300 - 48.0;

/// H5.S2.M5: hoja con resorte, arrastrable, que hereda la velocidad al soltar y que se puede
/// agarrar a mitad de camino.
void main() {
  testWidgets(
    'correcto: sube con el resorte y termina exactamente en su sitio',
    (t) async {
      await _montar(t);
      await t.tap(find.text('abrir'));
      await t.pump();
      await t.pump(const Duration(milliseconds: 100));
      final aMitad = _arriba(t);
      await t.pumpAndSettle();
      final fin = _arriba(t);
      expect(fin, _sitio);
      expect(aMitad, greaterThan(fin), reason: 'todavía venía subiendo');
      expect(aMitad, lessThan(800), reason: 'ya había arrancado');
    },
  );

  testWidgets('correcto: un tirón rápido hacia abajo la cierra', (t) async {
    await _montar(t);
    await t.tap(find.text('abrir'));
    await t.pumpAndSettle();
    await t.fling(
      find.text('contenido de la hoja'),
      const Offset(0, 200),
      2000,
    );
    await t.pumpAndSettle();
    expect(find.text('contenido de la hoja'), findsNothing);
  });

  testWidgets(
    'límite: un arrastre corto y lento la suelta y vuelve a su sitio',
    (t) async {
      await _montar(t);
      await t.tap(find.text('abrir'));
      await t.pumpAndSettle();
      final g = await t.startGesture(
        t.getCenter(find.text('contenido de la hoja')),
      );
      await g.moveBy(const Offset(0, 20));
      await g.moveBy(const Offset(0, 20));
      await g.moveBy(const Offset(0, 20));
      await t.pump();
      expect(_arriba(t), greaterThan(_sitio), reason: 'sigue al dedo');
      // Quieto antes de soltar: sin velocidad, la hoja no se cierra.
      await t.pump(const Duration(milliseconds: 300));
      await g.up();
      await t.pumpAndSettle();
      expect(find.text('contenido de la hoja'), findsOneWidget);
      expect(_arriba(t), _sitio, reason: 'vuelve a su lugar');
    },
  );

  testWidgets(
    'límite: se puede agarrar a mitad de la subida y seguir al dedo',
    (t) async {
      await _montar(t);
      await t.tap(find.text('abrir'));
      await t.pump();
      await t.pump(const Duration(milliseconds: 170));
      final antes = _arriba(t);
      expect(antes, greaterThan(_sitio));
      final g = await t.startGesture(
        t.getCenter(find.text('contenido de la hoja')),
      );
      await g.moveBy(const Offset(0, 20));
      await g.moveBy(const Offset(0, 20));
      await t.pump();
      expect(_arriba(t), greaterThan(antes - 1), reason: 'bajó con el dedo');
      await t.pump(const Duration(milliseconds: 300));
      await g.up();
      await t.pumpAndSettle();
      expect(find.text('contenido de la hoja'), findsOneWidget);
    },
  );

  testWidgets('límite: con reducir movimiento aparece de una vez', (t) async {
    await _montar(t, reducido: true);
    await t.tap(find.text('abrir'));
    await t.pump();
    await t.pump(const Duration(milliseconds: 16));
    expect(_arriba(t), _sitio);
  });

  testWidgets('inválido: tocar fuera la cierra sin devolver nada', (t) async {
    await _montar(t);
    await t.tap(find.text('abrir'));
    await t.pumpAndSettle();
    await t.tapAt(const Offset(200, 100));
    await t.pumpAndSettle();
    expect(find.text('contenido de la hoja'), findsNothing);
  });

  testWidgets('límite: sin indicar el asa, manda el tema (con asa)', (t) async {
    await _montar(t);
    await t.tap(find.text('abrir'));
    await t.pumpAndSettle();
    expect(
      t.widget<BottomSheet>(find.byType(BottomSheet)).showDragHandle,
      isTrue,
    );
  });
}
