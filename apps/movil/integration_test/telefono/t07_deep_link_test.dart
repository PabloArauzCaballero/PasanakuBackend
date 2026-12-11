// Fila: deep-link-intermitente H3.S1.M2 · CA: con la app en segundo plano, abrir el enlace de invitación
// muestra la invitación, 5 veces de 5. El enlace con su secreto NO se imprime ni se guarda.

import '_telefono.dart';

void main() {
  recorrido(
    'enlace de invitación con la app en segundo plano, 5/5',
    ['deep-link-intermitente/H3.S1.M2'],
    (t, filas) async {
      final f = filas.single;
      await entrar(t);
      var buenas = 0;
      for (var i = 1; i <= 5; i++) {
        final ok = await pedirManos(
          t,
          f,
          'Intento $i/5: mandá la app a segundo plano, abrí desde otra app (Mensajes/WhatsApp) un enlace '
          'de invitación de PRUEBA y tocalo. Tocá «Listo» si viste la invitación; «No pude» si no.',
        );
        if (ok) buenas++;
        f.paso('intento-$i', detalle: 'invitacion_vista=$ok');
        await f.captura(t, 'intento-$i');
      }
      f.paso('resumen', detalle: 'aciertos=$buenas/5');
      if (buenas != 5) f.falla('aciertos $buenas/5 (CA exige 5/5)');
    },
  );
}
