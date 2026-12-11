// Fila: app-arreglos-del-telefono H5.M2 · CA: tocar el botón de biometría muestra el PIN del sistema, también tras apagar la pantalla.

import '_telefono.dart';

void main() {
  recorrido(
    'botón de biometría muestra el PIN del sistema, también tras apagar la pantalla',
    ['app-arreglos-del-telefono/H5.M2'],
    (t, filas) async {
      final f = filas.single;
      await entrar(t);
      await exigirManos(
        t,
        f,
        'Mandá la app a segundo plano 70 s y volvé: aparece el candado. Tocá el botón de desbloqueo: debe salir el PIN del sistema. «Listo» si salió.',
      );
      await f.captura(t, '1-pin');
      await exigirManos(
        t,
        f,
        'Cancelá, apagá la pantalla (botón lateral), encendela y tocá el botón de nuevo: debe salir el PIN otra vez. «Listo» si salió.',
      );
      await f.captura(t, '2-tras-apagar');
    },
  );
}
