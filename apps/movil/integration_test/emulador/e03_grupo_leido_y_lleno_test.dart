// Filas: rediseno-bancario H6.S2.M10 (vista previa leída por la cámara) · t2-integracion H3.S5.M10 (grupo lleno).
// CA: el QR de invitación puesto en la escena muestra el grupo ANTES de unirse, y el enlace de un grupo completo lo
// dice y no ofrece pedir unirse. La prueba no toca «unirse» ni le pasa a la app el contenido del QR.

import 'package:aportaya_movil/pantallas/pasanaku/textos_enlace_del_grupo.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

void main() {
  recorrido(
    'grupo leído por cámara y grupo completo',
    ['emulador/vista-previa-del-grupo', 'emulador/grupo-lleno'],
    (t, filas) async {
      final [vista, lleno] = filas;
      await entrar(t);

      irA(t, '/pasanaku/escanear');
      await esperar(
        t,
        find.textContaining('Pasanaku de prueba emulador'),
        segundos: 90,
      );
      await dejarPintar(t);
      vista.paso('vista-previa', detalle: textosVisibles().join(' / '));
      await vista.captura(t, 'vista-previa');

      irA(t, '/g/${await datoDelPuente()}');
      await esperar(t, find.text(TextosEnlaceDelGrupo.grupoLleno));
      await dejarPintar(t);
      expect(find.byKey(const ValueKey('pedir-unirme')), findsNothing);
      lleno.paso('grupo-lleno', detalle: textosVisibles().join(' / '));
      await lleno.captura(t, 'grupo-lleno');
    },
  );
}
