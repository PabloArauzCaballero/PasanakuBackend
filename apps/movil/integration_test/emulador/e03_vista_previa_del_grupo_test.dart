// Fila: rediseno-bancario H6.S2.M10 — el QR de invitación leído por la cámara muestra la vista previa del
// grupo ANTES de unirse. La prueba no toca «unirse».

import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

void main() {
  recorrido('vista previa del grupo leída por cámara', [
    'emulador/vista-previa-del-grupo',
  ], (t, filas) async {
    final f = filas.first;
    await entrar(t);
    irA(t, '/pasanaku/escanear');
    await esperar(
      t,
      find.textContaining('Pasanaku de prueba emulador'),
      segundos: 90,
    );
    await dejarPintar(t);
    f.paso('vista-previa', detalle: textosVisibles().join(' / '));
    await f.captura(t, 'vista-previa');
  });
}
