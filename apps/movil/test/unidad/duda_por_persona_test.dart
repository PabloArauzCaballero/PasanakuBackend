import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/dominio/duda_anterior.dart';
import 'package:aportaya_movil/dominio/operacion_en_duda.dart';
import 'package:aportaya_movil/proveedores/idempotencia.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';

import '../comun.dart';

/// Dos personas en el mismo teléfono y una operación en duda que se resuelve al volver,
/// antes de que nada haya pedido una clave. Datos SINTÉTICOS.
String _token(String sub) =>
    'x.${base64Url.encode(utf8.encode(jsonEncode({'sub': sub})))}.x';

void main() {
  late ProviderContainer c;

  setUp(() {
    c = ProviderContainer(
      overrides: [almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria())],
    );
  });
  tearDown(() => c.dispose());

  Future<void> entra(String persona) =>
      c.read(sesionProvider).abrir(acceso: _token(persona));
  Future<void> sale() => c.read(sesionProvider).cerrar();
  Idempotencia claves() => c.read(idempotenciaProvider.notifier);

  test('A, B y otra vez A: la operación resuelta suelta su clave', () async {
    await entra('ana');
    final deAna = claves().claveDe('pagar', contenido: 'igual');
    final enDuda = OperacionEnDuda(
      ruta: '/sintetica',
      cuerpo: const {},
      clave: deAna,
      desde: DateTime.utc(2026),
      formularioId: 'pagar',
      contenido: 'igual',
    );
    await sale();
    await entra('beto');
    final deBeto = claves().claveDe('pagar', contenido: 'igual');
    await sale();
    await entra('ana');

    await c.read(repeticionProvider).terminar(enDuda);

    expect(claves().claveDe('pagar', contenido: 'igual'), isNot(deAna));
    await sale();
    await entra('beto');
    expect(claves().claveDe('pagar', contenido: 'igual'), deBeto);
  });
}
