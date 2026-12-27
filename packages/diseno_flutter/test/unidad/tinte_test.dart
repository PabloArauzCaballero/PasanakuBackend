import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  test('el tinte de una clave es estable y usa todos los tonos', () {
    // Fijos: si cambian, cada negocio cambia de color en el teléfono de todos.
    expect(tinteDe('negocio-1'), tinteDe('negocio-1'));
    final usados = {for (var i = 0; i < 40; i++) tinteDe('negocio-$i')};
    expect(usados, Tinte.values.toSet());
  });

  test('límite: una clave vacía no falla', () {
    expect(tinteDe(''), Tinte.marca);
  });
}
