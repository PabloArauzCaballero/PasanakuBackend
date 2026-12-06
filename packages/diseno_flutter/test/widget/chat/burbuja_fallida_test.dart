import 'package:aportaya_diseno/organismos/chat/burbuja_de_mensaje.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';

/// R0 #7: la burbuja fallida dice por qué y ofrece solo lo que sirve.
void main() {
  Widget burbuja({
    VoidCallback? onReintentar,
    VoidCallback? onEditar,
    String etiqueta = 'Editar',
  }) => conTema(
    BurbujaDeMensaje(
      esMia: true,
      hora: '',
      texto: 'hola',
      estado: EstadoDeEnvio.noSeEnvio,
      motivoDelFallo: 'La conversación está bloqueada.',
      onReintentar: onReintentar,
      onEditar: onEditar,
      etiquetaDeEditar: etiqueta,
    ),
  );

  testWidgets('correcto: motivo visible y en la etiqueta del lector', (
    t,
  ) async {
    await t.pumpWidget(burbuja(onEditar: () {}));
    expect(find.text('La conversación está bloqueada.'), findsOneWidget);
    expect(find.bySemanticsLabel(RegExp('bloqueada')), findsWidgets);
  });

  testWidgets('límite: sin onReintentar no hay «Reintentar»', (t) async {
    await t.pumpWidget(burbuja(onEditar: () {}));
    expect(find.text('Reintentar'), findsNothing);
    expect(find.text('Editar'), findsOneWidget);
  });

  testWidgets('ambas salidas llaman y miden 48 dp', (t) async {
    var reintentos = 0;
    var ediciones = 0;
    await t.pumpWidget(
      burbuja(onReintentar: () => reintentos++, onEditar: () => ediciones++),
    );
    for (final e in ['Reintentar', 'Editar']) {
      expect(
        t.getSize(find.widgetWithText(TextButton, e)).height,
        greaterThanOrEqualTo(48),
      );
    }
    await t.tap(find.text('Reintentar'));
    await t.tap(find.text('Editar'));
    expect((reintentos, ediciones), (1, 1));
  });

  testWidgets('inválido: sin estado de fallo no se pinta ninguna salida', (
    t,
  ) async {
    await t.pumpWidget(
      conTema(
        BurbujaDeMensaje(
          esMia: true,
          hora: '10:00',
          texto: 'hola',
          estado: EstadoDeEnvio.enviando,
          onReintentar: () {},
          onEditar: () {},
        ),
      ),
    );
    expect(find.text('Reintentar'), findsNothing);
    expect(find.text('Editar'), findsNothing);
  });

  testWidgets('la etiqueta de «Descartar» reemplaza a «Editar»', (t) async {
    await t.pumpWidget(burbuja(onEditar: () {}, etiqueta: 'Descartar'));
    expect(find.text('Descartar'), findsOneWidget);
    expect(find.text('Editar'), findsNothing);
  });
}
