import 'dart:io';

import 'package:aportaya_movil/dominio/errores.dart';
import 'package:flutter_test/flutter_test.dart';

/// H7.S1.M2: todo texto de error del catálogo está escrito para una persona. Recorre TODOS los
/// códigos `AP-…` que aparecen en `lib/dominio/errores*.dart` y exige, de cada mensaje:
/// no vacío, una oración terminada, ninguna jerga técnica y ninguna llave ni código dentro.
/// «Qué hacer» y «qué pasó» son juicios de redacción: este test cubre lo objetivo y el
/// informe `evidencia/h7-s1-m2-errores-crudos.txt` lista los que no traen una acción.
final _tecnico = RegExp(
  r'(exception|stack|trace\b|null\b|undefined|sql|select\b|insert\b|http|json|\b[45]\d\d\b|AP-[A-Z]|\{|\}|\$\{)',
  caseSensitive: false,
);

Set<String> _codigos() {
  final salida = <String>{};
  final patron = RegExp(r"'(AP-[A-Z0-9]+(?:-[A-Z0-9]+)*)'");
  for (final f in Directory('lib/dominio').listSync().whereType<File>()) {
    final nombre = f.uri.pathSegments.last;
    if (!nombre.startsWith('errores')) continue;
    for (final m in patron.allMatches(f.readAsStringSync())) {
      salida.add(m.group(1)!);
    }
  }
  return salida;
}

void main() {
  final codigos = _codigos();

  test('correcto: hay un catálogo que recorrer', () {
    expect(codigos.length, greaterThan(40));
  });

  test(
    'correcto: ningún mensaje del catálogo es técnico, vacío o sin cierre',
    () {
      final mal = <String>[];
      for (final c in codigos) {
        final m = mensajeDe(c);
        if (m.trim().isEmpty ||
            _tecnico.hasMatch(m) ||
            !RegExp(r'[.?!]$').hasMatch(m.trim())) {
          mal.add('$c → «$m»');
        }
      }
      expect(mal, isEmpty, reason: mal.join('\n'));
    },
  );

  test('límite: los genéricos por estado también son legibles', () {
    for (final estado in [401, 403, 404, 409, 422, 429, 500, 502, 503, 504]) {
      final m = mensajeDe('AP-DESCONOCIDO', estado: estado);
      expect(_tecnico.hasMatch(m), isFalse, reason: 'estado $estado → «$m»');
      expect(m.trim().isNotEmpty, isTrue);
    }
  });

  test('límite: sin conexión dice qué hacer sin culpar a la persona', () {
    final m = ErrorDeRed().mensaje;
    expect(m, contains('No hay conexión'));
    expect(_tecnico.hasMatch(m), isFalse);
  });

  test(
    'inválido: un código que no existe no filtra el código a la persona',
    () {
      final m = mensajeDe('AP-XX-99', estado: 500);
      expect(m, isNot(contains('AP-XX-99')));
      expect(m, isNot(contains('500')));
    },
  );

  test('inválido: el detector de jerga detecta jerga (control negativo)', () {
    for (final feo in [
      'NullPointerException',
      'HTTP 500',
      'SELECT * FROM x',
      '{"a":1}',
      'AP-CU01-03',
    ]) {
      expect(_tecnico.hasMatch(feo), isTrue, reason: feo);
    }
  });
}
