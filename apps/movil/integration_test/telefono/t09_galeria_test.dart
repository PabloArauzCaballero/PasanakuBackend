// Filas: rediseno-bancario H9.S1.M1 · dec5-rediseno H1.S1.M8 · dec6-rediseno-resto H1.S1.M8.
// CA: la galería final abre en el celular. La URL es privada: se pasa por el script, nunca se imprime.

import '_telefono.dart';

void main() {
  recorrido(
    'galería final abierta en el teléfono',
    [
      'rediseno-bancario/H9.S1.M1',
      'dec5-rediseno/H1.S1.M8',
      'dec6-rediseno-resto/H1.S1.M8',
    ],
    (t, filas) async {
      final f = filas.first;
      await montar(t);
      await exigirManos(
        t,
        f,
        'Abrí en el navegador del teléfono el enlace de la galería (el que te compartió Claude/Pablo). Verificá las 7 pantallas en claro y oscuro. «Listo» si abrió y se ve bien.',
      );
      await f.captura(t, 'galeria');
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
