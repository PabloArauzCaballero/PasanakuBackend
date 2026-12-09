@Tags(['capturas'])
library;

import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../ayudas_de_captura.dart';
import '../ayudas_de_video.dart';
import '../rediseno/adaptador_por_contrato.dart';
import '../rediseno/inventario.dart';
import '../rediseno/matriz.dart';

/// Videos de pantallas reales (enrutador real, API por contrato, datos sintéticos declarados):
/// H5.S2.M1 (entrada escalonada de Inicio) y H5.S2.M9 (diez segundos en cada pantalla raíz).
/// `AY_VIDEOS=<carpeta> flutter test test/capturas/movimiento/videos_de_pantallas_test.dart`.
const _tam = Size(412, 915);

PantallaDeCaptura _pantalla(String flujo, String nombre) => pantallasDeCaptura
    .firstWhere((p) => p.flujo == flujo && p.nombre == nombre);

Future<void> _aDosX(WidgetTester t) async {
  t.view.devicePixelRatio = 2;
  t.view.physicalSize = _tam * 2;
}

void main() {
  setUpAll(cargarFuentesReales);

  for (final (tema, brillo) in [
    ('claro', Brightness.light),
    ('oscuro', Brightness.dark),
  ]) {
    testWidgets('entrada escalonada de Inicio · $tema', (t) async {
      final (_, salir) = await montarRuta(
        t,
        _pantalla('billetera', 'inicio'),
        EstadoDeCaptura.datos,
        _tam,
        brillo,
        asentar: false,
      );
      await _aDosX(t);
      await grabarVideo(
        t,
        nombre: 'inicio-entrada__normal__$tema',
        duracion: const Duration(milliseconds: 2000),
      );
      await salir();
    });
  }

  // Diez segundos con la pantalla ya asentada: ¿algo se mueve solo?
  final raices = [
    ('inicio', _pantalla('billetera', 'inicio')),
    ('grupos', _pantalla('grupos', 'mi-estado')),
    ('tienda', _pantalla('tienda', 'tienda')),
    ('perfil', _pantalla('perfil', 'perfil')),
    ('ayuda', _pantalla('sistema', 'ayuda')),
  ];
  for (final (nombre, p) in raices) {
    testWidgets('diez segundos · $nombre', (t) async {
      final (_, salir) = await montarRuta(
        t,
        p,
        EstadoDeCaptura.datos,
        _tam,
        Brightness.light,
      );
      await _aDosX(t);
      await t.pump(const Duration(seconds: 1));
      final carpeta = await grabarVideo(
        t,
        nombre: 'diez-segundos__$nombre',
        duracion: const Duration(seconds: 10),
      );
      final cambian = await cuadrosQueCambian(t, carpeta);
      final destino = Platform.environment['AY_VIDEOS'];
      if (destino != null) {
        await t.runAsync(
          () => File('$destino/diez-segundos__$nombre.txt').writeAsString(
            '${cambian.length} de 300 cuadros distintos del anterior'
            '${cambian.isEmpty ? '' : ': ${cambian.join(',')}'}\n',
          ),
        );
      }
      await salir();
    });
  }
}
