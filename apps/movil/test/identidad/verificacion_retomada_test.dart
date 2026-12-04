import 'dart:convert';

import 'package:aportaya_movil/pantallas/identidad/dominio/estado_alta.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';

/// R-B-01 (REV-B del #590): si la sesión se cae en medio de la verificación desde
/// adentro de la app, la persona vuelve a entrar y sigue donde estaba, sin perder
/// lo cargado. Si entra otra persona, no ve nada de la anterior.
///
/// Tres niveles: correcto (misma persona: se retoma), límite (mientras no hay
/// sesión: el alta está vacía), inválido (entra otra persona: se descarta).
String _token(String sub) {
  String parte(Object v) =>
      base64Url.encode(utf8.encode(jsonEncode(v))).replaceAll('=', '');
  return '${parte({'alg': 'none'})}.${parte({'sub': sub})}.';
}

const _a = 'aaaaaaaa-0000-4000-8000-000000000001';
const _b = 'bbbbbbbb-0000-4000-8000-000000000002';

Future<(ProviderContainer, Sesion)> _verificandoComo(String usuario) async {
  final sesion = Sesion(AlmacenEnMemoria(), () => DateTime.utc(2026, 12, 4));
  await sesion.abrir(acceso: _token(usuario), refresco: 'r');
  final c = ProviderContainer(
    overrides: [sesionProvider.overrideWithValue(sesion)],
  );
  addTearDown(c.dispose);
  final alta = c.read(altaProvider.notifier);
  alta.empezarSoloVerificacion();
  alta.actualizarDatos(
    c.read(altaProvider).datos.copiarCon(numeroDocumento: '1234567'),
  );
  return (c, sesion);
}

void main() {
  test('correcto: la sesión se cae y al volver a entrar la misma persona sigue '
      'donde estaba, con lo cargado', () async {
    final (c, sesion) = await _verificandoComo(_a);
    final antes = c.read(altaProvider);
    expect(antes.modo, ModoDelAlta.soloVerificacion);

    await sesion.cerrar(motivo: MotivoDeSalida.cerrada);
    expect(c.read(altaProvider).datos.numeroDocumento, isEmpty);

    await sesion.abrir(acceso: _token(_a), refresco: 'r2');
    final despues = c.read(altaProvider);
    expect(despues.modo, ModoDelAlta.soloVerificacion);
    expect(despues.paso, antes.paso);
    expect(despues.datos.numeroDocumento, '1234567');

    // Volver a la pantalla no lo reinicia.
    c.read(altaProvider.notifier).empezarSoloVerificacion();
    expect(c.read(altaProvider).datos.numeroDocumento, '1234567');
  });

  test('inválido: si entra otra persona, no ve nada de la anterior', () async {
    final (c, sesion) = await _verificandoComo(_a);
    await sesion.cerrar(motivo: MotivoDeSalida.cerrada);

    await sesion.abrir(acceso: _token(_b), refresco: 'r2');
    expect(c.read(altaProvider).datos.numeroDocumento, isEmpty);
    expect(c.read(altaProvider).modo, isNot(ModoDelAlta.soloVerificacion));

    // Y si después vuelve la primera, tampoco: lo de A se descartó.
    await sesion.cerrar(motivo: MotivoDeSalida.cerrada);
    await sesion.abrir(acceso: _token(_a), refresco: 'r3');
    expect(c.read(altaProvider).datos.numeroDocumento, isEmpty);
  });

  test('límite: al terminar o abandonar la verificación no queda nada para '
      'retomar', () async {
    final (c, sesion) = await _verificandoComo(_a);
    c.read(altaProvider.notifier).reiniciar();
    await sesion.cerrar(motivo: MotivoDeSalida.cerrada);
    await sesion.abrir(acceso: _token(_a), refresco: 'r2');

    expect(c.read(altaProvider).datos.numeroDocumento, isEmpty);
  });
}
