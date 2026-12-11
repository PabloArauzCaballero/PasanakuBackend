// Filas: testflight H1.S3.M1, H1.S6.M3, H1.S8.M4 · CA: la app instalada abre sin cartel de bloqueo
// y la primera llamada al backend TEST no da error de red. Release: el script la corre con --release.
import 'package:aportaya_movil/pantallas/billetera/textos.dart';
import 'package:flutter_test/flutter_test.dart';

import '_telefono.dart';

void main() {
  recorrido(
    'arranque en el teléfono contra TEST',
    ['testflight/H1.S3.M1', 'testflight/H1.S6.M3', 'testflight/H1.S8.M4'],
    (t, filas) async {
      for (final f in filas) {
        f.paso('inicio');
      }
      await montar(t);
      final cartel = find.textContaining('actualiz', findRichText: true);
      for (final f in filas) {
        f.paso(
          'pantalla-inicial',
          detalle: 'textos=${textosVisibles().length}',
        );
        if (cartel.evaluate().isNotEmpty &&
            find.textContaining('versión').evaluate().isNotEmpty) {
          f.falla('cartel de bloqueo de plataforma visible');
        }
        await f.captura(t, 'pantalla-inicial');
      }
      await entrar(t);
      for (final f in filas) {
        f.paso(
          'sesion-contra-TEST',
          detalle:
              'billetera=${find.text(TextosBilletera.recargar).evaluate().isNotEmpty}',
        );
        if (find.text(TextosBilletera.recargar).evaluate().isEmpty) {
          f.falla('sin billetera tras entrar: error de red o de sesión');
        }
        await f.captura(t, 'billetera');
      }
      await exigirManos(
        t,
        filas.first,
        'Confirmá que ves la billetera sin ningún cartel de error ni de bloqueo.',
      );
    },
  );
}
