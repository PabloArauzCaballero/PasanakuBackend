// Filas: rediseno-bancario H6.S3.M5 (guías sobre la cámara) · H6.S2.M10 (marco del visor sobre la cámara).
// Cada pantalla real se monta sobre la cámara del emulador; no usa backend ni rostros.

import 'package:aportaya_diseno/tema.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/capturas_del_expediente.dart';
import 'package:aportaya_movil/pantallas/identidad/dominio/juez_de_pose.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_camara.dart';
import 'package:aportaya_movil/pantallas/identidad/pantalla_prueba_de_vida.dart';
import 'package:aportaya_movil/pantallas/identidad/textos_de_captura.dart';
import 'package:aportaya_movil/pantallas/pasanaku/pantalla_escanear.dart';
import 'package:camera/camera.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:mobile_scanner/mobile_scanner.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

Widget _sobre(Widget pantalla) => ProviderScope(
  key: UniqueKey(),
  child: MaterialApp(
    theme: temaDesde(Tokens.claro, Brightness.light),
    home: pantalla,
  ),
);

void main() {
  recorrido(
    'guías y marcos sobre la cámara',
    ['emulador/camara-del-alta'],
    (t, filas) async {
      final f = filas.first;
      final pantallas = <String, Widget>{
        'documento-anverso': const PantallaDeCamara(cara: CaraDelCarril.anverso),
        'documento-reverso': const PantallaDeCamara(cara: CaraDelCarril.reverso),
        'selfie': const PantallaDeCamara(cara: CaraDelCarril.selfie),
        'prueba-de-vida': const PantallaDePruebaDeVida(poses: PoseDeVida.values),
        'visor-qr': const PantallaEscanear(),
      };
      for (final MapEntry(key: nombre, value: pantalla) in pantallas.entries) {
        await t.pumpWidget(_sobre(pantalla));
        final vista = nombre == 'visor-qr'
            ? find.byType(MobileScanner)
            : find.byType(CameraPreview);
        await esperar(t, vista, segundos: 60);
        await dejarPintar(t, segundos: 6);
        if (nombre.startsWith('documento') || nombre == 'selfie') {
          expect(find.text(TextosDeCaptura.tomarFoto), findsOneWidget);
        }
        f.paso(nombre, detalle: textosVisibles().join(' / '));
        await f.captura(t, nombre);
        await t.pumpWidget(const SizedBox.shrink());
        await dejarPintar(t, segundos: 2);
      }
    },
  );
}
