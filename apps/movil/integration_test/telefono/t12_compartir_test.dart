// Fila: app-aprobacion-recarga-invitar H4.M2 · CA: el canal nativo bo.aportaya/compartir abre WhatsApp al número,
// SMS al número y la hoja de compartir con el mensaje. Los números usados son de ensayo y no se imprimen.
import 'package:flutter/services.dart';

import '_telefono.dart';

void main() {
  recorrido(
    'canal de compartir: WhatsApp, SMS y hoja del sistema',
    ['app-aprobacion-recarga-invitar/H4.M2'],
    (t, filas) async {
      final f = filas.single;
      await entrar(t);
      const canal = MethodChannel('bo.aportaya/compartir');
      for (final (metodo, args, que) in [
        (
          'whatsapp',
          {'telefono': '59170000000', 'texto': 'Prueba de ensayo'},
          'abre WhatsApp con el número y el mensaje',
        ),
        (
          'sms',
          {'telefono': '59170000000', 'texto': 'Prueba de ensayo'},
          'abre SMS con el número y el mensaje',
        ),
        (
          'otra',
          {'texto': 'Prueba de ensayo'},
          'abre la hoja de compartir con el mensaje',
        ),
      ]) {
        bool? r;
        try {
          r = await canal.invokeMethod<bool>(metodo, args);
        } on Object {
          r = null;
        }
        f.paso(metodo, detalle: 'canal_devolvio=$r');
        if (r != true) f.falla('$metodo: el canal no devolvió true');
        await exigirManos(
          t,
          f,
          'Confirmá que el sistema $que. Volvé a la app y tocá «Listo».',
        );
        await f.captura(t, metodo);
      }
    },
  );
}
