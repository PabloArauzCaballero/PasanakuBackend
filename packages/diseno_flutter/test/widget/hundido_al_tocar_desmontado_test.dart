import 'package:aportaya_diseno/atomos/hundido_al_tocar.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Con el dedo apoyado, lo que se toca puede desaparecer (se desplaza la lista, cambia la
/// pantalla). Soltar después no puede usar una animación ya liberada.
void main() {
  for (final cancelar in [false, true]) {
    testWidgets(
      '${cancelar ? 'cancelar' : 'soltar'} después de desmontarse no rompe',
      (t) async {
        await t.pumpWidget(
          const MaterialApp(
            home: Center(
              child: HundidoAlTocar(
                child: ColoredBox(
                  color: Colors.white,
                  child: SizedBox.square(dimension: 80),
                ),
              ),
            ),
          ),
        );
        final dedo = await t.startGesture(
          t.getCenter(find.byType(HundidoAlTocar)),
        );
        await t.pump(const Duration(milliseconds: 50));
        await t.pumpWidget(const MaterialApp(home: SizedBox()));
        await (cancelar ? dedo.cancel() : dedo.up());
        await t.pump();
        expect(t.takeException(), isNull);
      },
    );
  }
}
