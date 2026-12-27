import 'package:aportaya_movil/dominio/operacion_en_duda.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// La respuesta de una operación puede llegar cuando lo guardado en el teléfono ya es de otra
/// operación o de otra persona: solo se borra la que terminó. Datos SINTÉTICOS.
OperacionEnDuda _operacion(String clave) => OperacionEnDuda(
  ruta: '/billetera/transferencias',
  cuerpo: const {},
  clave: clave,
  desde: DateTime.utc(2026, 12, 26, 15),
);

void main() {
  final ahora = DateTime.utc(2026, 12, 26, 16);
  late String usuario;
  late AlmacenDeOperacionEnDuda almacen;

  setUp(() {
    usuario = 'ana';
    final telefono = AlmacenEnMemoria();
    almacen = AlmacenDeOperacionEnDuda(telefono, () async => usuario);
  });

  test('termina la guardada: se borra', () async {
    await almacen.guardar(_operacion('k1'));
    await almacen.terminar('k1');
    expect(await almacen.leer(), isNull);
  });

  test('termina una anterior: la que está en duda ahora queda', () async {
    await almacen.guardar(_operacion('k2'));
    await almacen.terminar('k1');
    expect((await almacen.leer())?.clave, 'k2');
  });

  test(
    'entró otra persona: ni se borra la suya ni se le anota la ajena',
    () async {
      await almacen.guardar(_operacion('de-ana'));
      usuario = 'beto';
      await almacen.guardar(_operacion('de-beto'));
      await almacen.terminar('de-ana');
      await almacen.apartar(_operacion('de-ana'), ahora);
      expect((await almacen.leer())?.clave, 'de-beto');
      expect(await almacen.porRepetir(ahora), isNull);
      usuario = 'ana';
      expect((await almacen.leer())?.clave, 'de-ana');
    },
  );
}
