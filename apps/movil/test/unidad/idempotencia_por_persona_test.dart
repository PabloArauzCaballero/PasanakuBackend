import 'dart:convert';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import 'package:aportaya_movil/proveedores/idempotencia.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';

import '../comun.dart';

/// g3-mora H1.S5.M7: dos personas en el mismo teléfono no comparten claves de intento, y
/// ninguna pierde la suya mientras la app sigue abierta. Datos SINTÉTICOS.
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

  test('correcto: la otra persona no hereda la clave pendiente', () async {
    await entra('ana');
    final deAna = claves().claveDe('crear', contenido: 'igual');
    await sale();
    await entra('beto');
    expect(claves().claveDe('crear', contenido: 'igual'), isNot(deAna));
  });

  test('correcto: quien vuelve a entrar retoma su clave', () async {
    await entra('ana');
    final deAna = claves().claveDe('crear');
    await sale();
    await entra('beto');
    claves().claveDe('crear');
    await sale();
    await entra('ana');
    expect(claves().claveDe('crear'), deAna);
  });

  test(
    'límite: a la misma persona se le vence la sesión: misma clave',
    () async {
      await entra('ana');
      final antes = claves().claveDe('crear');
      await sale();
      expect(claves().claveDe('crear'), antes);
      await entra('ana');
      expect(claves().claveDe('crear'), antes);
    },
  );

  test('límite: lo pedido sin sesión sigue siendo de quien entra', () async {
    final sinSesion = claves().claveDe('alta');
    await entra('ana');
    expect(claves().claveDe('alta'), sinSesion);
  });

  test(
    'inválido: la respuesta tardía de otra persona cierra solo la suya',
    () async {
      await entra('ana');
      final deAna = claves().claveDe('crear');
      await sale();
      await entra('beto');
      final deBeto = claves().claveDe('crear');
      claves().cerrar('crear', clave: deAna);
      expect(claves().claveDe('crear'), deBeto);
      await sale();
      await entra('ana');
      expect(claves().claveDe('crear'), isNot(deAna));
    },
  );
}
