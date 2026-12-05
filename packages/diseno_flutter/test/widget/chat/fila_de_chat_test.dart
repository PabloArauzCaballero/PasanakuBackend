import 'package:aportaya_diseno/organismos/chat/fila_de_chat.dart';
import 'package:flutter/material.dart';
import 'package:flutter/semantics.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

void main() {
  testWidgets('los no leídos se dicen con texto y el objetivo mide ≥ 48 dp', (
    t,
  ) async {
    final semantica = t.ensureSemantics();
    var tocada = false;
    await t.pumpWidget(
      conTema(
        FilaDeChat(
          nombre: 'Ferretería Sintética',
          ultimoMensaje: 'Audio de 0:42',
          hora: '10:42',
          noLeidos: 3,
          onTap: () => tocada = true,
        ),
      ),
    );
    expect(
      find.bySemanticsLabel(RegExp('Ferretería Sintética. 3 sin leer. Audio')),
      findsOneWidget,
    );
    expect(find.text('3'), findsOneWidget);
    expect(
      t
          .getSemantics(find.bySemanticsLabel(RegExp('Ferretería')))
          .getSemanticsData()
          .hasAction(SemanticsAction.tap),
      isTrue,
    );
    expect(t.getSize(find.byType(FilaDeChat)).height, greaterThanOrEqualTo(48));
    await t.tap(find.byType(FilaDeChat));
    expect(tocada, isTrue);
    semantica.dispose();
  });

  testWidgets(
    'sin no leídos no hay insignia; silenciada y bloqueada se anuncian',
    (t) async {
      await t.pumpWidget(
        conTema(
          const FilaDeChat(
            nombre: 'Socio',
            ultimoMensaje: 'Hola',
            hora: 'ayer',
            silenciada: true,
            bloqueada: true,
          ),
        ),
      );
      expect(find.text('0'), findsNothing);
      expect(
        find.bySemanticsLabel('Socio. silenciada. bloqueada. Hola. ayer'),
        findsOneWidget,
      );
    },
  );

  testWidgets(
    'más de 99 dice 99+; nombre largo no desborda a 360 dp con texto x2',
    (t) async {
      t.view.physicalSize = const Size(360, 640);
      t.view.devicePixelRatio = 1;
      addTearDown(t.view.reset);
      await t.pumpWidget(
        conTema(
          FilaDeChat(
            nombre: 'Un socio con un nombre larguísimo ' * 3,
            ultimoMensaje: 'Un mensaje también muy largo ' * 4,
            hora: '23:59',
            noLeidos: 120,
          ),
          escala: 2,
        ),
      );
      expect(find.text('99+'), findsOneWidget);
      expect(t.takeException(), isNull);
    },
  );
}
