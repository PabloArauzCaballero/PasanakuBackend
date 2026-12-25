import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

void main() {
  testWidgets('el estado de envío se lee en palabras, no solo en color', (
    t,
  ) async {
    for (final e in EstadoDeEnvio.values) {
      await t.pumpWidget(
        conTema(
          BurbujaDeMensaje(
            esMia: true,
            hora: '10:42',
            texto: 'hola',
            estado: e,
          ),
        ),
      );
      expect(find.text(e.texto), findsOneWidget);
      expect(
        find.bySemanticsLabel('Vos. hola. 10:42. ${e.texto}'),
        findsOneWidget,
      );
    }
  });

  testWidgets('borrado y retirado se dicen y no muestran contenido', (t) async {
    for (final r in ContenidoRetirado.values) {
      await t.pumpWidget(
        conTema(
          BurbujaDeMensaje(
            esMia: false,
            hora: '9:00',
            texto: 'no debería verse',
            retirado: r,
            reacciones: const [
              ReaccionVisible(emoji: '👍', nombre: 'Me gusta', cantidad: 1),
            ],
          ),
        ),
      );
      expect(find.text(r.texto), findsOneWidget);
      expect(find.text('no debería verse'), findsNothing);
      expect(find.text('👍'), findsNothing);
    }
  });

  testWidgets(
    'reacciones con nombre accesible; mantener apretado abre acciones',
    (t) async {
      var acciones = 0;
      await t.pumpWidget(
        conTema(
          BurbujaDeMensaje(
            esMia: false,
            hora: '9:00',
            texto: 'hola',
            onAcciones: () => acciones++,
            reacciones: const [
              ReaccionVisible(
                emoji: '❤️',
                nombre: 'Me encanta',
                cantidad: 2,
                mia: true,
              ),
            ],
          ),
        ),
      );
      expect(
        find.bySemanticsLabel('Me encanta, 2, incluida la tuya'),
        findsOneWidget,
      );
      await t.longPress(find.text('hola'));
      expect(acciones, 1);
    },
  );

  testWidgets('no se envió → reintentar con objetivo de 48 dp', (t) async {
    var reintentos = 0;
    await t.pumpWidget(
      conTema(
        BurbujaDeMensaje(
          esMia: true,
          hora: '9:00',
          texto: 'hola',
          estado: EstadoDeEnvio.noSeEnvio,
          onReintentar: () => reintentos++,
        ),
      ),
    );
    final boton = find.widgetWithText(TextButton, 'Reintentar');
    expect(t.getSize(boton).height, greaterThanOrEqualTo(48));
    await t.tap(boton);
    expect(reintentos, 1);
  });

  testWidgets('texto largo a 360 dp y letra x2 no desborda', (t) async {
    t.view.physicalSize = const Size(360, 800);
    t.view.devicePixelRatio = 1;
    addTearDown(t.view.reset);
    await t.pumpWidget(
      conTema(
        BurbujaDeMensaje(
          esMia: true,
          hora: '23:59',
          texto: 'palabra ' * 80,
          estado: EstadoDeEnvio.entregado,
        ),
        escala: 2,
      ),
    );
    expect(t.takeException(), isNull);
  });
}
