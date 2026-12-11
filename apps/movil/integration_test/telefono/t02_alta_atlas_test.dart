// Filas: alta-atlas-sesion-premium H10.S2.M2 · dec3-alta-atlas H1.S1.M4 · dec7-atlas H1.S1.M3 ·
// dec4-atlas H1.S1.M3 (parte alta) · rediseno-bancario H6.S3.M5 (pautas, cámara, prueba de vida).
// Alta completa con cámara real: la app se maneja sola hasta donde puede; la cámara y la prueba de vida
// exigen manos y se piden con confirmación.

import '_telefono.dart';

void main() {
  recorrido(
    'alta completa como Atlas con cámara real',
    [
      'alta-atlas-sesion-premium/H10.S2.M2',
      'dec3-alta-atlas/H1.S1.M4',
      'dec7-atlas/H1.S1.M3',
      'dec4-atlas/H1.S1.M3',
      'rediseno-bancario/H6.S3.M5',
    ],
    (t, filas) async {
      final f = filas.first;
      await montar(t);
      await f.captura(t, '1-portada');
      await exigirManos(
        t,
        f,
        'Recorré el tour hasta la última lámina y tocá su única acción. Luego tocá «Listo».',
      );
      await f.captura(t, '2-tour');
      await exigirManos(
        t,
        f,
        'Fase 1: completá correo y contraseña (de ensayo), pedí el código y escribilo. Tocá «Listo» al pasar a la fase 2.',
      );
      await f.captura(t, '3-fase1');
      await exigirManos(
        t,
        f,
        'Fase 2: pasá las 5 láminas de pautas. Luego aceptá el permiso de cámara cuando lo pida.',
      );
      await f.captura(t, '4-pautas-y-permiso');
      await exigirManos(
        t,
        f,
        'Escaneá anverso y reverso del documento de PRUEBA con el escáner. Probá «Usar esta foto igual» una vez.',
      );
      await f.captura(t, '5-escaner');
      await exigirManos(
        t,
        f,
        'Hacé la prueba de vida completa (seguí las poses). Debe terminar sin trabarse.',
      );
      await f.captura(t, '6-prueba-de-vida');
      await exigirManos(
        t,
        f,
        'Verificá que quedó subido el expediente y se muestra el estado de verificación.',
      );
      await f.captura(t, '7-estado');
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
