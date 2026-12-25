@Tags(['capturas'])
library;

import 'package:aportaya_movil/pantallas/arranque/pantalla_configuracion_invalida.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_tour.dart';
import 'package:aportaya_movil/pantallas/soporte/pantalla_bloqueo_plataforma.dart';
import 'package:aportaya_movil/pantallas/pasanaku/vista_enlace_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../../comun.dart';
import '../ayudas_de_captura.dart';

/// Evidencia visual de la sesión dec4 (2026-12-09): H6.S2.M4 «Invitar al grupo». Tres anchos, dos
/// temas. Se generan con `--update-goldens`; no son goldens de comparación. Datos sintéticos.
const _salida =
    '../../../../../docs/trabajo/2026-12-09-dec4-rediseno/evidencia/capturas';

const _anchos = {
  '360': Size(360, 780),
  '412': Size(412, 915),
  '768': Size(768, 1024),
};

Widget _invitar({String? nombre, String? enlace}) => Scaffold(
  appBar: AppBar(title: const Text('Invitar al grupo')),
  body: SingleChildScrollView(
    child: VistaEnlaceDelGrupo(
      nombre: nombre,
      enlace: enlace,
      expiraEn: DateTime.utc(2026, 12, 16, 15),
      trabajando: false,
      alCrear: () {},
      alCompartirQr: (_) {},
      alCompartirEnlace: (_) {},
      alCopiar: (_) {},
      alGenerarOtro: () {},
      alAnular: () {},
    ),
  ),
);

void main() {
  setUpAll(cargarFuentesReales);
  for (final MapEntry(key: ancho, value: tam) in _anchos.entries) {
    for (final (brillo, tema) in [
      (Brightness.light, 'claro'),
      (Brightness.dark, 'oscuro'),
    ]) {
      for (final (estado, nombre, enlace) in [
        (
          'con-enlace',
          'Las Comadres',
          'https://app.aportaya.example/unirse/ABC123',
        ),
        ('sin-enlace', 'Las Comadres', null),
      ]) {
        testWidgets('invitar · $estado · $ancho · $tema', (t) async {
          await montarParaCaptura(
            t,
            _invitar(nombre: nombre, enlace: enlace),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: 1.0,
          );
          await asentar(t);
          await fotoDeCaptura(
            t,
            '$_salida/invitar-$estado-$ancho-$tema.png',
            'invitar $estado $ancho $tema',
          );
        });
      }

      for (final lamina in [1, 4]) {
        testWidgets('tour · lámina $lamina · $ancho · $tema', (t) async {
          await montarParaCaptura(
            t,
            const PantallaDeTour(),
            dioSimulado().dio,
            brillo,
            tam,
            escalaDeTexto: 1.0,
          );
          await asentar(t);
          for (var i = 1; i < lamina; i += 1) {
            await t.tap(find.text('Siguiente'));
            await t.pumpAndSettle();
          }
          await fotoDeCaptura(
            t,
            '$_salida/tour-$lamina-$ancho-$tema.png',
            'tour $lamina $ancho $tema',
          );
        });
      }
      testWidgets('configuración inválida · $ancho · $tema', (t) async {
        t.platformDispatcher.platformBrightnessTestValue = brillo;
        addTearDown(t.platformDispatcher.clearAllTestValues);
        t.view.physicalSize = tam;
        t.view.devicePixelRatio = 1;
        addTearDown(t.view.reset);
        await t.pumpWidget(const PantallaConfiguracionInvalida());
        await t.pumpAndSettle();
        await fotoDeCaptura(
          t,
          '$_salida/configuracion-invalida-$ancho-$tema.png',
          'configuracion invalida $ancho $tema',
        );
      });
      testWidgets('bloqueo de plataforma · $ancho · $tema', (t) async {
        await montarParaCaptura(
          t,
          const PantallaBloqueoPlataforma(),
          dioSimulado().dio,
          brillo,
          tam,
          escalaDeTexto: 1.0,
        );
        await asentar(t);
        await fotoDeCaptura(
          t,
          '$_salida/bloqueo-plataforma-$ancho-$tema.png',
          'bloqueo plataforma $ancho $tema',
        );
      });
    }
  }
}
