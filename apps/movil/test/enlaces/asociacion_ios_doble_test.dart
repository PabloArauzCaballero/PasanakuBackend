import 'dart:convert';
import 'dart:io';

import 'package:aportaya_movil/navegacion/enlaces_profundos.dart';
import 'package:flutter_test/flutter_test.dart';

/// CU-188 en iPhone, contra un DOBLE de la decisión de iOS (regla 65). No
/// prueba un iPhone: firmar con el permiso exige la cuenta de Apple.
///
/// Contrato: el archivo de asociación del dominio nombra `EQUIPO.paquete` y los
/// caminos; la app declara `applinks:<dominio>`. El equipo es inventado.
const _dominio = 'enlaces.ejemplo.test';
const _equipo = 'ZZZZ000000';
const _codigo = 'Ab3dEf7hJk';

/// El archivo tal como lo arma el arranque del contenedor, con ese equipo.
Map<String, dynamic> _asociacion() {
  final guion = File('docker/asociacion-de-enlaces.sh').readAsStringSync();
  final molde = RegExp(r"'(\{.applinks.*\})\\n'").firstMatch(guion)!.group(1)!;
  return jsonDecode(molde.replaceFirst('%s', _equipo)) as Map<String, dynamic>;
}

/// El doble: lo que iOS haría con un enlace tocado, o null si va al navegador.
bool _iosAbriria(Map<String, dynamic>? asociacion, Uri enlace) {
  if (asociacion == null || enlace.scheme != 'https') return false;
  if (enlace.host != _dominio) return false;
  final paquete = RegExp(r'PRODUCT_BUNDLE_IDENTIFIER = ([\w.]+);')
      .firstMatch(
        File('ios/Runner.xcodeproj/project.pbxproj').readAsStringSync(),
      )!
      .group(1)!;
  final detalle = (asociacion['applinks']['details'] as List).single;
  if (!(detalle['appIDs'] as List).contains('$_equipo.$paquete')) return false;
  return (detalle['components'] as List).any((c) {
    final patron = (c['/'] as String).replaceAll('*', '');
    return enlace.path.startsWith(patron);
  });
}

void main() {
  Uri enlace(
    String camino, {
    String host = _dominio,
    String esquema = 'https',
  }) => Uri.parse('$esquema://$host$camino');

  test('aceptado · /e/ y /q/ los toma la app y abre su pantalla', () {
    final asociacion = _asociacion();
    for (final via in ['e', 'q']) {
      final tocado = enlace('/$via/$_codigo');
      expect(_iosAbriria(asociacion, tocado), isTrue);
      expect(rutaInternaDesde(tocado), '/enlace/$via/$_codigo');
    }
  });

  test(
    'limite · sin archivo va al navegador; sin código la app no abre nada',
    () {
      expect(_iosAbriria(null, enlace('/e/$_codigo')), isFalse);
      for (final camino in ['/e/', '/q/${_codigo}x']) {
        expect(_iosAbriria(_asociacion(), enlace(camino)), isTrue);
        expect(
          rutaInternaDesde(enlace(camino))?.startsWith('/enlace/') ?? false,
          isFalse,
        );
      }
    },
  );

  test('invalido · otro dominio, sin https u otro camino no los toma', () {
    final asociacion = _asociacion();
    for (final ajeno in [
      enlace('/e/$_codigo', host: 'otro.ejemplo.test'),
      enlace('/e/$_codigo', esquema: 'http'),
      enlace('/p/$_codigo'),
      enlace('/eq/$_codigo'),
    ]) {
      expect(_iosAbriria(asociacion, ajeno), isFalse, reason: '$ajeno');
    }
  });
}
