import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

/// `docker/podar_fuentes.dart` saca de la web las fuentes que nadie usa. Si el código empieza a usar una, en el
/// navegador saldría con cuadraditos: esto lo corta antes.
void main() {
  test(
    'nadie usa un grosor de Lucide ni las fuentes declaradas por el paquete de diseño',
    () {
      final usan = <String>[];
      for (final carpeta in ['lib', '../../packages/diseno_flutter/lib']) {
        for (final f in Directory(
          carpeta,
        ).listSync(recursive: true).whereType<File>()) {
          if (!f.path.endsWith('.dart') || f.path.contains('/catalogo/')) {
            continue;
          }
          final codigo = f.readAsStringSync();
          if (RegExp(r'LucideIcons\.\w+?[1-6]00\b').hasMatch(codigo) ||
              RegExp(
                '''(fontPackage: *['"]|fontFamily: *['"]packages/|TextStyle\\([^()]*package:)''',
              ).hasMatch(codigo)) {
            usan.add(f.path);
          }
        }
      }
      expect(usan, isEmpty);
    },
  );
}
