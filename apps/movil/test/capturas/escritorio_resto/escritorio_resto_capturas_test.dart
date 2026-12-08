@Tags(['capturas'])
library;

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../escritorio_comun.dart';
import '../ayudas_de_captura.dart';
import '../rediseno/adaptador_por_contrato.dart';
import '../rediseno/inventario.dart';
import '../rediseno/matriz.dart';

/// Evidencia visual de CORR-D2: las pantallas fuera del shell con la app envuelta como en
/// el navegador. NO son goldens de comparación y los PNG no se versionan
/// (`evidencia/capturas/.gitignore`):
/// `flutter test test/capturas/escritorio_resto --update-goldens`.
const _salida =
    '../../../../../docs/trabajo/2026-12-04-corr-d2-escritorio-resto/evidencia/capturas';

const _nombres = [
  'portada',
  'tour',
  'ingreso',
  'mfa',
  'registro',
  'pautas',
  'contrato',
  'bienvenida',
  'unirse',
  'escanear',
  'verificar-identidad',
  'verificacion-de-sesion',
];

/// Las de red, además en carga, vacío y error (1280, claro).
const _conEstados = ['unirse', 'verificacion-de-sesion'];

const _anchos = {
  '1280': Size(1280, 800),
  '1440': Size(1440, 900),
  '768': Size(768, 1024),
  '412': Size(412, 915),
};

Future<void> _foto(
  WidgetTester t,
  PantallaDeCaptura p,
  EstadoDeCaptura estado,
  Size tam,
  Brightness brillo,
  String archivo,
) async {
  final (_, salir) = await montarRuta(
    t,
    p,
    estado,
    tam,
    brillo,
    envolver: comoEnLaWeb,
  );
  final excepcion = t.takeException();
  await expectLater(
    find.byType(MaterialApp),
    matchesGoldenFile('$_salida/$archivo.png'),
  );
  await salir();
  expect(excepcion, isNull, reason: '$archivo: sin excepción');
}

void main() {
  setUpAll(cargarFuentesReales);

  for (final nombre in _nombres) {
    final p = pantallasDeCaptura.firstWhere((p) => p.nombre == nombre);
    for (final MapEntry(key: vp, value: tam) in _anchos.entries) {
      for (final MapEntry(key: tema, value: brillo) in temasDeCaptura.entries) {
        testWidgets('$nombre · $vp · $tema', (t) async {
          await _foto(
            t,
            p,
            EstadoDeCaptura.datos,
            tam,
            brillo,
            '${nombre}__${vp}__$tema',
          );
        });
      }
    }
    if (!_conEstados.contains(nombre)) continue;
    for (final estado in EstadoDeCaptura.values) {
      if (estado == EstadoDeCaptura.datos) continue;
      testWidgets('$nombre · ${estado.name} · 1280 · claro', (t) async {
        await _foto(
          t,
          p,
          estado,
          _anchos['1280']!,
          Brightness.light,
          'estados/${nombre}__${estado.name}__1280__claro',
        );
      });
    }
  }
}
