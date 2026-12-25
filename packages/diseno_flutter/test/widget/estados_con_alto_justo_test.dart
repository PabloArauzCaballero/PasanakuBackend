import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/organismos/estado_error.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

class _Falla implements ErrorPresentable {
  const _Falla();
  @override
  String get mensaje =>
      'No pudimos traer tus grupos. Probá de nuevo en un momento.';
  @override
  String? get trazaId => 'traza-sintetica';
  @override
  bool get sinConexion => false;
}

/// R2: con el dibujo grande, un vacío o un error en un lugar de alto fijo se desbordaba y
/// cortaba «Volver a intentar». La acción se ve y se toca siempre.
void main() {
  for (final brillo in Brightness.values) {
    for (final escala in [1.0, 2.0]) {
      for (final alto in [200.0, 260.0, 340.0]) {
        testWidgets('320x$alto, letra $escala, ${brillo.name}', (t) async {
          t.view.physicalSize = const Size(320, 640);
          t.view.devicePixelRatio = 1;
          addTearDown(t.view.reset);
          var toques = 0;
          Future<void> montar(Widget estado) async {
            await t.pumpWidget(
              conTema(
                Scaffold(
                  body: Align(
                    alignment: Alignment.topCenter,
                    child: SizedBox(height: alto, child: estado),
                  ),
                ),
                brillo: brillo,
                escala: escala,
                pantallaEntera: true,
              ),
            );
            await t.pumpAndSettle();
            expect(t.takeException(), isNull);
          }

          Future<void> tocarEntero(String texto) async {
            final boton = find.ancestor(
              of: find.text(texto),
              matching: find.byWidgetPredicate((w) => w is ButtonStyleButton),
            );
            final lugar = t.getRect(boton);
            expect(lugar.top, greaterThanOrEqualTo(0));
            expect(lugar.bottom, lessThanOrEqualTo(alto));
            await t.tap(boton);
          }

          await montar(
            EstadoError(error: const _Falla(), reintentar: () => toques++),
          );
          await tocarEntero('Volver a intentar');
          expect(toques, 1);

          await montar(
            EstadoVacio(
              titulo: 'Todavía no tenés grupos',
              mensaje: 'Cuando armes o te unas a un grupo, aparece acá.',
              accion: FilledButton(
                onPressed: () => toques++,
                child: const Text('Crear'),
              ),
            ),
          );
          await tocarEntero('Crear');
          expect(toques, 2);
        });
      }
    }
  }

  testWidgets(
    'límite: dos acciones altas se desplazan y se llega a la última',
    (t) async {
      var toques = 0;
      await t.pumpWidget(
        conTema(
          SizedBox(
            height: 220,
            child: EstadoVacio(
              mensaje: 'Todavía no hay nada.',
              accion: Column(
                children: [
                  FilledButton(onPressed: () {}, child: const Text('Primera')),
                  const SizedBox(height: 60),
                  FilledButton(
                    onPressed: () => toques++,
                    child: const Text('Segunda'),
                  ),
                ],
              ),
            ),
          ),
          escala: 2,
        ),
      );
      await t.pumpAndSettle();
      expect(t.takeException(), isNull);
      await t.ensureVisible(find.text('Segunda'));
      await t.pumpAndSettle();
      await t.tap(find.text('Segunda'));
      expect(toques, 1);
    },
  );

  testWidgets('correcto: con alto de sobra se ve el dibujo', (t) async {
    await t.pumpWidget(conTema(const EstadoVacio(mensaje: 'Nada todavía.')));
    await t.pumpAndSettle();
    expect(find.byType(Icon), findsOneWidget);
  });
}
