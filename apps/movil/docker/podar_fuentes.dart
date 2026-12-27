// Saca de la web construida las fuentes que la app no usa. El navegador baja TODAS las de FontManifest.json antes del
// primer cuadro, y ahí llegan las del catálogo de componentes (widgetbook), los seis grosores de Lucide y una segunda
// copia de las nuestras (la que declara el paquete de diseño; la app usa la de su propio pubspec).
//
//   dart docker/podar_fuentes.dart build/web
//
// `test/despliegue/fuentes_podadas_test.dart` corta si el código empieza a usar alguna de las que se sacan.
import 'dart:convert';
import 'dart:io';

final sobran = RegExp(r'^packages/(widgetbook/|aportaya_diseno/|lucide_icons_flutter/Lucide\d00$)');

void main(List<String> args) {
  final assets = '${args.single}/assets';
  final manifiesto = File('$assets/FontManifest.json');
  final familias = (jsonDecode(manifiesto.readAsStringSync()) as List).cast<Map<String, dynamic>>();
  final quedan = [
    for (final f in familias)
      if (!sobran.hasMatch(f['family'] as String)) f,
  ];
  if (quedan.length == familias.length) {
    throw StateError('no había nada que podar: cambiaron los nombres de las familias');
  }
  String archivo(Object? fuente) => (fuente as Map<String, dynamic>)['asset'] as String;
  final usados = {for (final f in quedan) ...(f['fonts'] as List).map(archivo)};
  var bytes = 0;
  for (final f in familias) {
    if (!sobran.hasMatch(f['family'] as String)) continue;
    for (final a in (f['fonts'] as List).map(archivo)) {
      final fichero = File('$assets/$a');
      if (usados.contains(a) || !fichero.existsSync()) continue;
      bytes += fichero.lengthSync();
      fichero.deleteSync();
    }
  }
  manifiesto.writeAsStringSync(jsonEncode(quedan));
  stdout.writeln('podar-fuentes: ${familias.length - quedan.length} familias fuera, $bytes bytes');
}
