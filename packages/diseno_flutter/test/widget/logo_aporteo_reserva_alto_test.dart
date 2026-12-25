import 'package:aportaya_diseno/atomos/logo_aporteo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

/// Lo que está debajo del logo no se mueve cuando la imagen termina de cargar: el alto está
/// reservado desde el primer cuadro.
void main() {
  for (final (nombre, marca) in [
    ('logo', const LogoAporteo(ancho: 200)),
    ('logo compacto', const LogoAporteo(ancho: 144)),
    ('isotipo', const IsotipoAporteo(ancho: 72)),
  ]) {
    testWidgets('$nombre: mismo tamaño antes y después de cargar', (t) async {
      imageCache.clear();
      final debajo = find.text('debajo');
      await t.pumpWidget(
        MaterialApp(home: Column(children: [marca, const Text('debajo')])),
      );
      final antes = t.getTopLeft(debajo).dy;
      expect(t.widget<RawImage>(find.byType(RawImage)).image, isNull);
      final imagen = t.widget<Image>(find.byType(Image)).image;
      await t.runAsync(
        () => precacheImage(imagen, t.element(find.byType(Image))),
      );
      await t.pump();
      expect(t.widget<RawImage>(find.byType(RawImage)).image, isNotNull);
      expect(antes, greaterThan(50));
      expect(t.getTopLeft(debajo).dy, antes);
    });
  }
}
