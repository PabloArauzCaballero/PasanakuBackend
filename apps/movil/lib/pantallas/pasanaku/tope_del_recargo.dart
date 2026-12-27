import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/dinero/interpretar.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import 'crear_grupo_textos.dart';

/// El máximo que admite el contrato (R-GRP-24, `grupos.yaml`), en la moneda del grupo. También es lo que
/// rige cuando el grupo no fija el suyo. El servidor lo vuelve a comprobar (AP-CU20-11).
const topeMaximoDelRecargo = '100.00';

/// Lo que la persona escribió en el tope, leído como importe del contrato. Vacío es válido: sin [monto] y
/// sin [error]. Un texto que no es un importe NO equivale a vacío: tiene su error y no deja avanzar.
({String? monto, String? error}) leerTope(String escrito) {
  if (escrito.trim().isEmpty) return (monto: null, error: null);
  final monto = interpretarMontoEscrito(escrito);
  if (monto == null) {
    return (monto: null, error: TextosCrearGrupo.topeNoEsMonto);
  }
  if (!RegExp('[1-9]').hasMatch(monto)) {
    return (monto: null, error: TextosCrearGrupo.topeEnCero);
  }
  if (superaElTope(monto, topeMaximoDelRecargo)) {
    return (monto: null, error: topeExcedido(topeMaximoDelRecargo));
  }
  return (monto: monto, error: null);
}

/// Compara centavos enteros. Un número que no entra en un entero también se pasa.
bool superaElTope(String monto, String maximo) {
  try {
    return centavosDe(monto) > centavosDe(maximo);
  } on FormatException {
    return true;
  }
}

String topeExcedido(String maximo) =>
    TextosCrearGrupo.topeExcedido(formatearMonto(monto: maximo, moneda: 'BOB'));

/// «Recargo por atraso: como máximo Bs 35,50 por cuota», para revisar antes de crear.
String resumenDelTope(String? tope) => TextosCrearGrupo.topeResumen(
  formatearMonto(monto: tope ?? topeMaximoDelRecargo, moneda: 'BOB'),
);

/// El campo opcional. [errorDelServidor] manda sobre lo que se lee acá.
class CampoTopeDelRecargo extends StatelessWidget {
  const CampoTopeDelRecargo({
    super.key,
    required this.controlador,
    required this.onChanged,
    this.errorDelServidor,
  });

  final TextEditingController controlador;
  final VoidCallback onChanged;
  final String? errorDelServidor;

  @override
  Widget build(BuildContext context) => Campo(
    etiqueta: TextosCrearGrupo.topeEtiqueta,
    controlador: controlador,
    prefijo: prefijoDe('BOB'),
    tipoDeTeclado: const TextInputType.numberWithOptions(decimal: true),
    formateadores: [FilteringTextInputFormatter.allow(RegExp('[0-9.,]'))],
    ayuda: TextosCrearGrupo.topeAyuda,
    // Con la letra grande la ayuda y el error ocupan más renglones: no se cortan.
    lineasDeAyuda: 8,
    lineasDeError: 8,
    error: errorDelServidor ?? leerTope(controlador.text).error,
    onChanged: (_) => onChanged(),
  );
}
