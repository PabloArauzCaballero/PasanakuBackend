import 'package:aportaya_diseno/organismos/chat/selector_de_reacciones.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

const _opciones = [
  OpcionDeReaccion(emoji: '👍', nombre: 'Me gusta', elegida: true),
  OpcionDeReaccion(emoji: '❤️', nombre: 'Me encanta'),
  OpcionDeReaccion(emoji: '😂', nombre: 'Me divierte'),
  OpcionDeReaccion(emoji: '😮', nombre: 'Me sorprende'),
  OpcionDeReaccion(emoji: '😢', nombre: 'Me entristece'),
  OpcionDeReaccion(emoji: '🙏', nombre: 'Gracias'),
];

void main() {
  testWidgets('cada reacción se anuncia por su nombre y mide 48 dp', (t) async {
    final s = t.ensureSemantics();
    final elegidas = <int>[];
    await t.pumpWidget(
      conTema(
        SelectorDeReacciones(opciones: _opciones, onElegir: elegidas.add),
      ),
    );
    for (final o in _opciones) {
      final f = find.bySemanticsLabel(o.nombre);
      expect(f, findsOneWidget);
      expect(t.getSize(find.text(o.emoji).first).height, lessThanOrEqualTo(48));
    }
    for (final c in find.byType(InkResponse).evaluate()) {
      final caja = c.renderObject! as RenderBox;
      expect(caja.size.width, greaterThanOrEqualTo(48));
      expect(caja.size.height, greaterThanOrEqualTo(48));
    }
    expect(
      t.getSemantics(find.bySemanticsLabel('Me gusta')),
      matchesSemantics(
        label: 'Me gusta',
        isButton: true,
        isSelected: true,
        hasSelectedState: true,
        hasTapAction: true,
      ),
    );
    await t.tap(find.text('🙏'));
    expect(elegidas, [5]);
    s.dispose();
  });

  testWidgets('a 360 dp con letra x2 entra sin desbordar', (t) async {
    t.view.physicalSize = const Size(360, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(
      conTema(
        SelectorDeReacciones(opciones: _opciones, onElegir: (_) {}),
        escala: 2,
      ),
    );
    expect(t.takeException(), isNull);
  });
}
