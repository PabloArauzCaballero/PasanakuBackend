@Tags(['capturas'])
library;

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../comun.dart';
import 'ayudas_de_captura.dart';

/// REV-C R-C-03 y CORR-C H4: evidencia visual de la barra con «Tienda» seleccionada y del
/// catálogo, con las fuentes reales: 320, 360 y 412 px × claro y oscuro × letra 1× y 2×, y
/// el detalle de una oferta. Catálogo = las 5 ofertas SINTÉTICAS de
/// infra/seeders/dev/21-catalogo-aliados-demo.json, servidas por un doble del contrato. NO son
/// goldens de comparación: se escriben con `--update-goldens` para mirarlas.
const _salida =
    '../../../../docs/trabajo/2026-12-04-corr-c-marketplace/evidencia/capturas';

Map<String, dynamic> _pub(
  String n,
  String titulo,
  String aliado,
  String monto,
  int dias,
) => {
  'publicacionId': 'c47a0000-0000-4000-8000-0000000000d$n',
  'aliado': {
    'socioId': 'c47a0000-0000-4000-8000-0000000000a1',
    'nombre': aliado,
  },
  'titulo': titulo,
  'descripcion': 'Producto SINTÉTICO de demostración: no existe ni se vende.',
  'imagenUrl': 'https://imagenes.ejemplo.invalid/demo/d$n.png',
  'precio': {'monto': monto, 'moneda': 'BOB'},
  'entregaEstimadaDias': dias,
  'publicadaDesde': '2026-12-03T12:00:00Z',
  'vigenteHasta': null,
};

final _demo = [
  _pub(
    '1',
    'Canasta familiar de demostración',
    'Aliado de demostración 1 · Almacén',
    '85.00',
    2,
  ),
  _pub(
    '2',
    'Bolsa de verduras de demostración',
    'Aliado de demostración 1 · Almacén',
    '40.00',
    1,
  ),
  _pub(
    '3',
    'Auriculares de demostración',
    'Aliado de demostración 2 · Tecnología',
    '320.00',
    5,
  ),
  _pub(
    '4',
    'Teléfono de demostración',
    'Aliado de demostración 2 · Tecnología',
    '1250.00',
    7,
  ),
  _pub(
    '5',
    'Juego de ollas de demostración',
    'Aliado de demostración 3 · Hogar',
    '460.50',
    4,
  ),
];

Dio _catalogoDeDemo() {
  final (:dio, :adaptador) = dioSimulado();
  adaptador.onGet(
    '/publicidad/catalogo',
    (s) =>
        s.reply(200, {'items': _demo, 'proximoFecha': null, 'proximoId': null}),
  );
  adaptador.onGet(
    '/publicidad/catalogo/c47a0000-0000-4000-8000-0000000000d4',
    (s) => s.reply(200, _demo[3]),
  );
  return dio;
}

Future<void> _foto(
  WidgetTester t,
  String inicial,
  String nombre,
  double ancho,
  Brightness brillo,
  double escala,
) async {
  t.view.physicalSize = Size(ancho, 760);
  t.view.devicePixelRatio = 1;
  t.platformDispatcher.textScaleFactorTestValue = escala;
  addTearDown(t.view.reset);
  addTearDown(t.platformDispatcher.clearAllTestValues);
  final router = crearEnrutador(
    inicial: inicial,
    sesion: await sesionActivaDePrueba(),
  );
  await t.pumpWidget(
    ProviderScope(
      overrides: [dioProvider.overrideWithValue(_catalogoDeDemo())],
      child: MaterialApp.router(
        debugShowCheckedModeBanner: false,
        theme: temaDesde(Tokens.claro, Brightness.light),
        darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
        themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
        routerConfig: router,
      ),
    ),
  );
  await t.pumpAndSettle();
  await fotoDeCaptura(t, '$_salida/$nombre.png', nombre);
}

void main() {
  setUpAll(cargarFuentesReales);
  const temas = [('claro', Brightness.light), ('oscuro', Brightness.dark)];

  for (final ancho in [320.0, 360.0, 412.0]) {
    for (final (tema, brillo) in temas) {
      for (final escala in [1.0, 2.0]) {
        final nombre = 'tienda__${ancho.toInt()}__${tema}__x${escala.toInt()}';
        testWidgets(
          nombre,
          (t) => _foto(t, '/alianzas/tienda', nombre, ancho, brillo, escala),
        );
      }
    }
  }
  for (final (tema, brillo) in temas) {
    for (final escala in [1.0, 2.0]) {
      final nombre = 'detalle__360__${tema}__x${escala.toInt()}';
      testWidgets(
        nombre,
        (t) => _foto(
          t,
          '/alianzas/tienda/c47a0000-0000-4000-8000-0000000000d4',
          nombre,
          360,
          brillo,
          escala,
        ),
      );
    }
  }
}
