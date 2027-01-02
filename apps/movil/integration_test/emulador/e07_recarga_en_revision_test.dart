// Fila: matriz de lo mostrado, «recarga en revisión» por pantalla. El registro pendiente lo escribe el anfitrión en la
// base desechable (DOBLE declarado: el proveedor de prueba no sabe cobrar sin acreditar) al ver la captura del QR.
import 'package:aportaya_movil/pantallas/billetera/acciones_de_saldo.dart';
import 'package:aportaya_movil/pantallas/billetera/textos.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_recarga.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';

void main() {
  recorrido(
    'recarga con el pago en revisión',
    ['emulador/recarga-en-revision'],
    (t, filas) async {
      final f = filas.first;
      await entrar(t);
      await tocar(
        t,
        find.descendant(
          of: find.byType(AccionesDeSaldo),
          matching: find.text(TextosBilletera.cargar),
        ),
      );
      await esperar(t, find.text(TextosBilletera.montoARecargar));
      await tocar(
        t,
        find.byWidgetPredicate(
          (w) =>
              w is Text && (w.data ?? '').replaceAll('\u00a0', ' ') == 'Bs 50',
        ),
      );
      await tocar(t, find.text(TextosDeRecarga.verElCosto));
      await esperar(t, find.text(TextosDeRecarga.aPagar));
      await tocar(
        t,
        find.widgetWithText(FilledButton, TextosBilletera.generarQr),
      );
      await esperar(t, find.text(TextosBilletera.simularPago));
      await f.captura(t, 'qr');
      await esperar(t, find.text(TextosDeRecarga.pagoEnRevision), segundos: 90);
      expect(find.text(TextosDeRecarga.pagoEnRevisionDetalle), findsOneWidget);
      expect(find.text(TextosBilletera.simularPago), findsNothing);
      await f.captura(t, 'en-revision');
    },
  );
}
