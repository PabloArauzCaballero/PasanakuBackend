import 'dart:io';

import 'package:aportaya_movil/navegacion/enlaces_profundos.dart';
import 'package:aportaya_movil/navegacion/ruta_del_aviso.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';

import '../comun.dart';

/// Ningún botón, aviso ni enlace termina en «todavía no está disponible» ni en una ruta que no
/// existe. Los destinos salen del código, así que uno nuevo entra solo a la prueba.
final _fuentes = {
  for (final f in Directory('lib').listSync(recursive: true).whereType<File>())
    if (f.path.endsWith('.dart')) f.path: f.readAsStringSync(),
};

const _ir =
    r'\.(?:go|push|pushReplacement|replace)(?:<[^>]*>)?\(\s*(?:[^,()]+\?\?\s*)?';

/// `'/grupos/$id'` → `/grupos/x`, sin consulta: solo importa a qué pantalla lleva.
String _concreta(String literal) => literal
    .replaceAll(RegExp(r'\$\{[^}]*\}'), 'x')
    .replaceAll(RegExp(r'\$\w+'), 'x')
    .split('?')
    .first;

/// Lo que un nombre vale: `const rutaX = '/a'` o `rutaX(String id) => '/a/$id'`.
/// Una variable de paso (`ruta`) no dice nada: otra clase puede usar el mismo nombre.
String? _valorDe(String nombre) {
  if (const {'ruta', 'destino', 'inicial'}.contains(nombre)) return null;
  final declaracion = RegExp(
    '\\b$nombre\\s*(?:\\([^)]*\\))?\\s*(?:=|=>)\\s*[\'"](/[^\'"]*)[\'"]',
  );
  for (final texto in _fuentes.values) {
    if (declaracion.firstMatch(texto) case final m?) return m[1];
  }
  return null;
}

/// Destino → el archivo que lo usa.
Map<String, String> _destinos() {
  final r = <String, String>{};
  for (final MapEntry(key: archivo, value: texto) in _fuentes.entries) {
    for (final m in RegExp('$_ir\'(/[^\']*)\'').allMatches(texto)) {
      r[_concreta(m[1]!)] = archivo;
    }
    for (final m in RegExp('$_ir([A-Za-z_]\\w*)').allMatches(texto)) {
      if (_valorDe(m[1]!) case final v?) r[_concreta(v)] = archivo;
    }
  }
  for (final d in destinosDeAvisos) {
    r[d] = 'aviso';
  }
  return r;
}

void main() {
  /// Por qué [destino] no sirve, o `null` si abre una pantalla.
  String? problema(BuildContext contexto, GoRouter rutas, String destino) {
    final lista = rutas.configuration.findMatch(Uri.parse(destino));
    if (lista.isError || lista.isEmpty) return 'no existe';
    final coincidencia = lista.last;
    final ruta = coincidencia.route;
    final estado = coincidencia.buildState(
      rutas.configuration,
      lista,
      metadata: const {},
    );
    if (ruta.redirect case final redirigir?) {
      final a = redirigir(contexto, estado);
      if (a is String && a != destino) return problema(contexto, rutas, a);
    }
    final Widget pantalla;
    try {
      if (ruta.builder == null) return null;
      pantalla = ruta.builder!(contexto, estado);
    } catch (_) {
      // Pide algo que solo trae la navegación real (`extra`): la pantalla existe.
      return null;
    }
    return '${pantalla.runtimeType}' == '_AunNoDisponible'
        ? 'dice que no está disponible'
        : null;
  }

  Future<Map<String, String>> revisar(
    WidgetTester t,
    Map<String, String> destinos,
  ) async {
    final sesion = await sesionActivaDePrueba();
    addTearDown(sesion.dispose);
    final rutas = crearEnrutador(sesion: sesion);
    addTearDown(rutas.dispose);
    late BuildContext contexto;
    await t.pumpWidget(
      Builder(
        builder: (c) {
          contexto = c;
          return const SizedBox();
        },
      ),
    );
    return {
      for (final MapEntry(key: destino, value: archivo) in destinos.entries)
        '$destino ($archivo)': ?problema(contexto, rutas, destino),
    };
  }

  testWidgets('correcto: cada destino de la app abre una pantalla', (t) async {
    final destinos = _destinos();
    expect(destinos.length, greaterThan(40), reason: 'no se leyó el código');
    expect(await revisar(t, destinos), isEmpty);
  });

  testWidgets('límite: los enlaces de afuera también', (t) async {
    final malos = await revisar(t, {for (final b in rutasBaseDeEnlaces) b: ''});
    final conAlgoMas = await revisar(t, {
      for (final b in rutasBaseDeEnlaces) '$b/x': '',
    });
    expect([
      for (final b in rutasBaseDeEnlaces)
        if (malos.containsKey('$b ()') && conAlgoMas.containsKey('$b/x ()')) b,
    ], isEmpty);
  });

  testWidgets('inválido: un destino que no existe se nota', (t) async {
    expect(await revisar(t, {'/pasanaku/no-existe': ''}), hasLength(1));
  });
}
