// Filas: dec4-recarga-tanda2 H3.S1.M3 · dec3-atlas-campania H2.S2.M2 · CA: capturas de la recarga desde la app
// en TEST en el iPhone/TestFlight. El recorrido automático es el de `recarga_en_test_vivo.dart`; acá se confirma a mano.
import 'package:aportaya_movil/pantallas/billetera/acciones_de_saldo.dart';
import 'package:aportaya_movil/pantallas/billetera/textos.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_recarga.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '_telefono.dart';

void main() {
  recorrido(
    'recarga en TEST desde el teléfono, con capturas',
    ['dec4-recarga-tanda2/H3.S1.M3', 'dec3-atlas-campania/H2.S2.M2'],
    (t, filas) async {
      final f = filas.first;
      await entrar(t);
      await f.captura(t, '1-inicio');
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
          (w) => w is Text && (w.data ?? '').replaceAll(' ', ' ') == 'Bs 50',
        ),
      );
      await tocar(t, find.text(TextosDeRecarga.verElCosto));
      await esperar(t, find.text(TextosDeRecarga.aPagar));
      await f.captura(t, '2-cotizacion');
      await tocar(
        t,
        find.widgetWithText(FilledButton, TextosBilletera.generarQr),
      );
      await esperar(t, find.text(TextosBilletera.simularPago));
      await f.captura(t, '3-qr');
      await tocar(t, find.text(TextosBilletera.simularPago));
      await esperar(
        t,
        find.text(TextosBilletera.volverALaBilletera),
        segundos: 60,
      );
      await f.captura(t, '4-acreditada');
      await exigirManos(
        t,
        f,
        'Confirmá que las 4 capturas muestran la pantalla correcta (sin datos de personas reales). «Listo» si es así.',
      );
      for (final o in filas.skip(1)) {
        o.paso('comparte-recorrido-con', detalle: f.id);
      }
    },
  );
}
