import 'package:flutter/material.dart';

import '../../tokens/tokens.dart';

/// La caja de una burbuja: las mías en el tono de marca, las recibidas en la superficie, y
/// siempre con contorno, porque ninguno de los dos rellenos se despega solo del fondo. Una
/// [fallo] no se ve como lo enviado, y el rojo de su pie no se lee sobre el verde oscuro.
BoxDecoration cajaDeBurbuja(
  Tokens t, {
  required bool esMia,
  required bool retirada,
  required bool fallo,
}) {
  final (relleno, contorno) = retirada
      ? (Colors.transparent, t.fieldBorder)
      : fallo
      ? (t.surface, t.err)
      : esMia
      ? (t.brandBg, t.brandTexto.withValues(alpha: 0.35))
      : (t.surface, t.fieldBorder);
  const redondo = Radius.circular(Radios.lg);
  const pico = Radius.circular(Radios.sm);
  return BoxDecoration(
    color: relleno,
    border: Border.all(color: contorno, width: Borde.fino),
    borderRadius: BorderRadiusDirectional.only(
      topStart: redondo,
      topEnd: redondo,
      bottomStart: esMia ? redondo : pico,
      bottomEnd: esMia ? pico : redondo,
    ),
  );
}
