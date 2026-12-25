// Fila: face-id-ios H1.S1.M4 · CA: entra con Face ID sin contraseña tras cerrar la app (iPhone de Pablo).

import '_telefono.dart';

void main() {
  recorrido(
    'Face ID: entra sin contraseña tras cerrar la app',
    ['face-id-ios/H1.S1.M4'],
    (t, filas) async {
      final f = filas.single;
      await entrar(t);
      await exigirManos(
        t,
        f,
        'Ajustes > Face ID: confirmá que Face ID está activo para la app. Tocá «Listo».',
      );
      f.paso(
        'arranque-en-frio',
        detalle: 'remontaje del árbol, no proceso nuevo',
      );
      await montar(t);
      await exigirManos(
        t,
        f,
        'La app debe pedir Face ID, no la contraseña. Mirá a la cámara frontal y tocá «Listo» si entraste.',
      );
      await f.captura(t, '1-tras-face-id');
      await exigirManos(
        t,
        f,
        'Repetí cancelando Face ID: la app debe ofrecer el código del teléfono, sin mostrar la contraseña de la cuenta. «Listo» si fue así.',
      );
      await f.captura(t, '2-cancelado');
    },
  );
}
