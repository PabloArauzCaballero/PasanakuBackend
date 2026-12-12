// Filas: enlace-de-grupo-qr H5.M1 · H6.M3 (parte enlace https) · CA: /g/<código> abre la app (App Links verificados)
// y dos teléfonos reales recorren el flujo. El código del grupo NO se imprime.

import '_telefono.dart';

void main() {
  recorrido(
    'enlace https /g/<código> abre la app en teléfonos reales',
    ['enlace-de-grupo-qr/H5.M1', 'enlace-de-grupo-qr/H6.M3'],
    (t, filas) async {
      final f = filas.first;
      await entrar(t);
      await exigirManos(
        t,
        f,
        'Android: en una terminal corré `adb shell pm get-app-links bo.aportaya` y confirmá «verified» (el script ya lo guarda). «Listo» si dice verified.',
      );
      await exigirManos(
        t,
        f,
        'Desde otra app abrí un enlace https://…/g/<código> de un grupo de PRUEBA con la app cerrada: debe abrir la app en la vista previa del grupo.',
      );
      await f.captura(t, '1-abre-app');
      await exigirManos(
        t,
        f,
        'Repetí con la app en segundo plano. «Listo» si abrió la misma vista previa.',
      );
      await f.captura(t, '2-segundo-plano');
      await exigirManos(
        t,
        f,
        'Con un SEGUNDO teléfono, escaneá el QR del grupo y unite. «Listo» si quedó dentro.',
      );
      await f.captura(t, '3-union');
    },
  );
}
