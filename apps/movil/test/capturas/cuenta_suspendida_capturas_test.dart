@Tags(['capturas'])
library;

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/dominio/cliente.dart';
import 'package:aportaya_movil/localizacion.dart';
import 'package:aportaya_movil/navegacion/acceso_a_rutas.dart';
import 'package:aportaya_movil/proveedores/sesion.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';

import '../alianzas/doble_de_la_tienda.dart' show rechazo;
import '../comun.dart';
import '../cuenta_suspendida/doble_de_la_medida.dart';
import 'ayudas_de_captura.dart';

/// E4 · la cuenta suspendida, en tres anchos y dos temas. Escribe a evidencia/ (gitignored): se miran, no
/// se comparan. Contra el doble de E17 y E1; datos SINTÉTICOS.
const _salida =
    '../../../../docs/trabajo/2026-12-25-e4-cuenta-suspendida/evidencia/capturas';

final Map<String, (String, (int, Object?), bool)> _escenas = {
  'responder': (rutaDeCuentaSuspendida, (200, medida()), true),
  'apelar': (
    rutaDeCuentaSuspendida,
    (
      200,
      medida(
        causal: 'FRAUDE_CON_EVIDENCIA',
        estado: 'DECIDIDA',
        mas: const {'apelarHasta': '2027-01-05T03:59:59Z'},
      ),
    ),
    true,
  ),
  'neutra': (rutaDeCuentaSuspendida, (200, {'hayMedida': false}), false),
  'error': (rutaDeCuentaSuspendida, (503, rechazo('AP-INT-03')), true),
  // Con el pago en proceso y soporte abierto: en la cuenta y en la cuota.
  'proceso-cuenta': (rutaDeCuentaSuspendida, (200, medida()), true),
  'proceso-cuota': (
    '/pasanaku/obligaciones/$cuotaDePrueba/aportar',
    (200, medida()),
    true,
  ),
  'escribir': (
    '$rutaDeCuentaSuspendida/$idDeLaMedida/descargo',
    (200, medida()),
    true,
  ),
};

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: nombre, value: (ruta, respuesta, pagar))
      in _escenas.entries) {
    for (final (ancho, tamano) in const [
      ('movil', Size(360, 800)),
      ('tablet', Size(768, 1024)),
      ('escritorio', Size(1280, 800)),
    ]) {
      for (final brillo in Brightness.values) {
        final archivo =
            '$nombre-$ancho-${brillo == Brightness.dark ? 'oscuro' : 'claro'}';
        testWidgets(archivo, (t) async {
          t.view.physicalSize = nombre == 'proceso-cuenta'
              ? Size(tamano.width, 1500)
              : tamano;
          t.view.devicePixelRatio = 1;
          addTearDown(t.view.reset);
          final sesion = await sesionLimitada();
          final rutas = enrutadorDeLaApp(sesion, ruta);
          addTearDown(rutas.dispose);
          await t.pumpWidget(
            ProviderScope(
              retry: (_, _) => null,
              overrides: [
                almacenSeguroProvider.overrideWithValue(AlmacenEnMemoria()),
                dioProvider.overrideWithValue(
                  servidorDeLaCuenta(
                    mia: () => respuesta,
                    pagar: pagar,
                    enProceso: nombre.startsWith('proceso'),
                    soporte: nombre.startsWith('proceso')
                        ? () => (200, {'elementos': <Object>[]})
                        : null,
                  ),
                ),
                sesionProvider.overrideWithValue(sesion),
                relojDeSesionProvider.overrideWithValue(
                  () => DateTime.utc(2026, 12, 29, 15),
                ),
              ],
              child: MaterialApp.router(
                debugShowCheckedModeBanner: false,
                theme: temaDesde(Tokens.claro, Brightness.light),
                darkTheme: temaDesde(Tokens.oscuro, Brightness.dark),
                themeMode: brillo == Brightness.dark
                    ? ThemeMode.dark
                    : ThemeMode.light,
                supportedLocales: idiomasDeLaApp,
                localizationsDelegates: delegadosDeIdioma,
                routerConfig: rutas,
              ),
            ),
          );
          for (var i = 0; i < 4; i++) {
            await t.runAsync(
              () => Future<void>.delayed(const Duration(milliseconds: 60)),
            );
            await t.pump(const Duration(milliseconds: 400));
          }
          await fotoDeCaptura(t, '$_salida/$archivo.png', archivo);
          await t.pumpWidget(const SizedBox());
          await t.pump(const Duration(minutes: 1));
        });
      }
    }
  }
}
