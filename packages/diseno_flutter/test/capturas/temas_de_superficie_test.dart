import 'dart:io';

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';

/// Evidencia H3.S1.M3: `BottomSheetTheme`, `DialogTheme` y `SnackBarTheme` del tema real, sin
/// ningún estilo local, en claro y oscuro (6 capturas). NO son goldens de comparación.
/// `flutter test test/capturas/temas_de_superficie_test.dart --update-goldens`
const _salida =
    '../../../../docs/trabajo/2026-10-21-rediseno-bancario/evidencia/componentes/despues';

Future<void> _fuentes() async {
  Future<void> familia(String nombre, List<String> rutas) async {
    final c = FontLoader(nombre);
    for (final r in rutas) {
      c.addFont(File(r).readAsBytes().then((b) => ByteData.view(b.buffer)));
    }
    await c.load();
  }

  await familia('Bricolage', [
    for (final w in [600, 700, 800]) 'lib/fuentes/Bricolage-$w.ttf',
  ]);
  await familia('Instrument', [
    for (final w in [400, 500, 600]) 'lib/fuentes/Instrument-$w.ttf',
  ]);
  final cache =
      Platform.environment['PUB_CACHE'] ??
      '${Platform.environment['HOME']}/.pub-cache';
  await familia('packages/lucide_icons_flutter/Lucide', [
    '$cache/hosted/pub.dev/lucide_icons_flutter-3.1.20/assets/lucide.ttf',
  ]);
  final sdk = Platform.environment['FLUTTER_ROOT'];
  if (sdk != null) {
    await familia('MaterialIcons', [
      '$sdk/bin/cache/artifacts/material_fonts/MaterialIcons-Regular.otf',
    ]);
  }
}

void main() {
  setUpAll(_fuentes);
  for (final (tema, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    for (final pieza in ['hoja', 'dialogo', 'snackbar']) {
      testWidgets('$pieza · $tema', (t) async {
        t.view.physicalSize = const Size(360, 640);
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        debugDisableShadows = false;
        late BuildContext ctx;
        await t.pumpWidget(
          MaterialApp(
            theme: temaDesde(Tokens.claro, Brightness.light),
            darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
            themeMode: brillo == Brightness.dark
                ? ThemeMode.dark
                : ThemeMode.light,
            debugShowCheckedModeBanner: false,
            home: Builder(
              builder: (c) {
                ctx = c;
                return const Scaffold(
                  body: Center(child: Text('Pantalla de fondo')),
                );
              },
            ),
          ),
        );
        switch (pieza) {
          case 'hoja':
            showModalBottomSheet<void>(
              context: ctx,
              builder: (_) => const SizedBox(
                width: double.infinity,
                child: Padding(
                  padding: EdgeInsets.all(Espacio.s5),
                  child: Text('Hoja inferior con el tema de hojas'),
                ),
              ),
            );
          case 'dialogo':
            showDialog<void>(
              context: ctx,
              builder: (_) => AlertDialog(
                title: const Text('¿Salir sin guardar?'),
                content: const Text('Lo que cargaste se va a perder.'),
                actions: [
                  TextButton(onPressed: () {}, child: const Text('Seguir')),
                  FilledButton(onPressed: () {}, child: const Text('Salir')),
                ],
              ),
            );
          default:
            ScaffoldMessenger.of(ctx).showSnackBar(
              SnackBar(
                content: const Text('Listo, tu aporte quedó guardado'),
                action: SnackBarAction(label: 'Ver', onPressed: () {}),
              ),
            );
        }
        await t.pumpAndSettle();
        await expectLater(
          find.byType(MaterialApp),
          matchesGoldenFile('$_salida/h3-s1-m3-$pieza-$tema.png'),
        );
        debugDisableShadows = true;
      });
    }
  }
}
