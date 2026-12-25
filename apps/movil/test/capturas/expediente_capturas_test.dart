@Tags(['capturas'])
library;

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/localizacion.dart';
import 'package:aportaya_movil/navegacion/rutas.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/dominio/responder_el_caso.dart';
import 'package:aportaya_movil/pantallas/pasanaku/expediente/rutas_del_expediente.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:dio/dio.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../alianzas/doble_de_la_tienda.dart' show rechazo, responderSegun;
import '../comun.dart';
import '../pasanaku/expediente_de_ejemplo.dart';
import 'ayudas_de_captura.dart';

/// E4 · el caso por mora, en 360×800, 768×1024 y 1280×800, claro y oscuro, dentro del shell real y con
/// las fuentes reales. Escribe a evidencia/ (gitignored): se miran, no se comparan. Doble declarado de
/// garantia 5.1; datos SINTÉTICOS.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e4-descargo-por-mora/evidencia/capturas';

const _tamanos = {
  'movil': Size(360, 800),
  'tablet': Size(768, 1024),
  'escritorio': Size(1280, 800),
};

final _caso = rutaDelExpediente(idDelCaso);

final Map<String, (String, List<Map<String, dynamic>>, int)> _escenas = {
  'lista': (
    rutaDeMisExpedientes,
    [
      expediente(),
      expediente(
        id: otroCaso,
        situacion: 'EN_PLAZO_DE_APELACION',
        descargo: rechazado(),
      ),
      expediente(id: '$otroCaso-c', situacion: 'TERMINADO'),
    ],
    200,
  ),
  'lista-vacia': (rutaDeMisExpedientes, [], 200),
  'lista-error': (rutaDeMisExpedientes, [], 503),
  'caso-responder': (_caso, [expediente()], 200),
  'caso-sin-fecha': (_caso, [expediente(hasta: null)], 200),
  'caso-apelar': (
    _caso,
    [expediente(situacion: 'EN_PLAZO_DE_APELACION', descargo: rechazado())],
    200,
  ),
  'caso-firme': (
    _caso,
    [expediente(situacion: 'FIRME', descargo: rechazado())],
    200,
  ),
  'escribir': (
    rutaDelEscrito(idDelCaso, TipoDeEscrito.descargo),
    [expediente()],
    200,
  ),
};

Future<void> _montar(
  WidgetTester t,
  (String, List<Map<String, dynamic>>, int) escena,
  Size tamano,
  Brightness brillo, {
  double letra = 1,
}) async {
  final (ruta, casos, estado) = escena;
  t.view.physicalSize = tamano;
  t.view.devicePixelRatio = 1;
  t.platformDispatcher.textScaleFactorTestValue = letra;
  addTearDown(t.view.reset);
  addTearDown(t.platformDispatcher.clearAllTestValues);
  final Dio dio = dioSimulado().dio;
  responderSegun(
    dio,
    '/incumplimientos/mios',
    (_) => estado == 200
        ? (
            200,
            {'items': casos, 'pagina': 1, 'limite': 50, 'total': casos.length},
          )
        : (estado, rechazo('AP-INT-03')),
  );
  if (casos.isNotEmpty) {
    responderSegun(
      dio,
      '/incumplimientos/mios/$idDelCaso',
      (_) => (200, casos.first),
    );
  }
  final sesion = await sesionActivaDePrueba();
  final enrutador = crearEnrutador(inicial: ruta, sesion: sesion);
  addTearDown(enrutador.dispose);
  await t.pumpWidget(
    ProviderScope(
      retry: (_, _) => null,
      overrides: [
        almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
        dioProvider.overrideWithValue(dio),
        sesionProvider.overrideWithValue(sesion),
        relojDeSesionProvider.overrideWithValue(
          () => DateTime.utc(2026, 12, 29, 15),
        ),
      ],
      child: MaterialApp.router(
        debugShowCheckedModeBanner: false,
        theme: temaDesde(Tokens.claro, Brightness.light),
        darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
        themeMode: brillo == Brightness.dark ? ThemeMode.dark : ThemeMode.light,
        supportedLocales: idiomasDeLaApp,
        localizationsDelegates: delegadosDeIdioma,
        routerConfig: enrutador,
      ),
    ),
  );
  for (var i = 0; i < 4; i++) {
    await t.runAsync(
      () => Future<void>.delayed(const Duration(milliseconds: 60)),
    );
    await t.pump(const Duration(milliseconds: 400));
  }
}

void main() {
  setUpAll(cargarFuentesReales);

  Future<void> foto(
    WidgetTester t,
    String nombre,
    (String, List<Map<String, dynamic>>, int) escena,
    Size tamano,
    Brightness brillo,
    double letra,
  ) async {
    await _montar(t, escena, tamano, brillo, letra: letra);
    await fotoDeCaptura(t, '$_salida/$nombre.png', nombre);
    await t.pumpWidget(const SizedBox());
    await t.pump(const Duration(minutes: 1));
  }

  for (final MapEntry(key: nombre, value: escena) in _escenas.entries) {
    for (final MapEntry(key: equipo, value: tamano) in _tamanos.entries) {
      for (final (tema, brillo) in [
        ('claro', Brightness.light),
        ('oscuro', Brightness.dark),
      ]) {
        final archivo = '${nombre}__${equipo}__$tema';
        testWidgets(
          archivo,
          (t) => foto(t, archivo, escena, tamano, brillo, 1),
        );
      }
    }
    testWidgets(
      '${nombre}__320x2',
      (t) => foto(
        t,
        '${nombre}__320x2',
        escena,
        const Size(320, 1600),
        Brightness.light,
        2,
      ),
    );
  }
}
