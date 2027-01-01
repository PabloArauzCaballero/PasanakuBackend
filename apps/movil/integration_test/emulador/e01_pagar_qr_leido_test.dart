// Filas: t2-integracion H3.S5.M10 · cierre-recorridos H1.S2.M10 («pagar por QR», pantalla).
// CA: la app lee con SU cámara un QR de cobro puesto en la escena del emulador y lo paga una sola vez,
// contra los servicios reales de la pila local. La prueba nunca le pasa el contenido del QR a la app.

import 'package:aportaya_diseno/atomos/campo_o_t_p.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_de_pago.dart';
import 'package:aportaya_movil/pantallas/billetera/textos_del_segundo_factor_de_retiro.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

import '../telefono/_telefono.dart';
import '_emulador.dart';

void main() {
  recorrido('pagar un QR leído con la cámara', ['emulador/pagar-por-qr'], (
    t,
    filas,
  ) async {
    final f = filas.first;
    final pagar = find.byKey(const ValueKey('pagar-qr'));
    // Son seis celdas: escribir los seis números en la primera los reparte, como al pegar.
    final celdas = find.descendant(
      of: find.byType(CampoOTP),
      matching: find.byType(EditableText),
    );
    await entrar(t);
    irA(t, '/billetera/pagar');
    await f.captura(t, '1-visor');

    await esperar(t, pagar, segundos: 90);
    await dejarPintar(t, segundos: 2);
    f.paso('leido-por-camara', detalle: textosVisibles().join(' / '));
    await f.captura(t, '2-confirmar');

    // Límite: dos toques seguidos abren un solo pago.
    // Los dos van al mismo punto: el primero puede cambiar la pantalla antes del segundo.
    final boton = t.getCenter(pagar);
    await t.tapAt(boton);
    await t.tapAt(boton);
    await esperar(t, celdas);

    // Error: un código equivocado no paga y lo dice.
    final bueno = await codigoDelAutenticador();
    await t.enterText(celdas.first, bueno == '000000' ? '111111' : '000000');
    await esperar(t, find.byType(Alerta));
    await dejarPintar(t);
    expect(find.text(TextosDePago.pagado), findsNothing);
    f.paso('codigo-equivocado', detalle: textosVisibles().join(' / '));
    await f.captura(t, '3-codigo-equivocado');

    // Cada desafío admite un solo intento: la pantalla obliga a pedir otro.
    await tocar(t, find.text(TextosSegundoFactorDeRetiro.pedirOtroCodigo));
    await esperar(t, celdas);
    await t.enterText(celdas.first, await codigoNuevo(t));
    try {
      await esperar(t, find.text(TextosDePago.pagado), segundos: 60);
    } on TestFailure {
      // Si no pagó, que quede escrito qué decía la pantalla.
      f.paso('tras-el-codigo', detalle: textosVisibles().join(' / '));
      await f.captura(t, '4-sin-pagar');
      rethrow;
    }
    await dejarPintar(t);
    f.paso('pagado', detalle: textosVisibles().join(' / '));
    await f.captura(t, '4-comprobante');

    // El mismo QR otra vez delante de la cámara: ya está usado y no se cobra de nuevo.
    await tocar(t, find.text(TextosDePago.listo));
    await dejarPintar(t);
    irA(t, '/billetera/pagar');
    await esperar(t, find.text(TextosDePago.noSeLeyo), segundos: 90);
    await dejarPintar(t);
    f.paso('qr-usado', detalle: textosVisibles().join(' / '));
    await f.captura(t, '5-qr-ya-usado');
  });
}
