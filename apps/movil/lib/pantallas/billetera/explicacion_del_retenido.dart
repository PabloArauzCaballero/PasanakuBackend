import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// UX-M-22: «Retenido Bs 150,00» se mostraba sin decir qué es ni si sirve para pagar.
/// `consultarSaldo` solo trae el total retenido (sin el motivo ni la fecha de cada
/// reserva), así que la app explica lo que es cierto para todo retenido y no inventa a
/// qué aporte corresponde. Con el retenido en cero no se dice nada.
class ExplicacionDelRetenido extends StatelessWidget {
  const ExplicacionDelRetenido({super.key, required this.monto});

  /// Cadena decimal del servidor (nunca `double`).
  final String monto;

  /// `0`, `0.00`: comparación de texto, sin pasar por double (91.1.1).
  static bool aplica(String monto) =>
      !RegExp(r'^-?0+(\.0+)?$').hasMatch(monto.trim());

  static const texto =
      'Lo retenido sigue siendo tuyo, pero está reservado para algo que ya '
      'aceptaste (un aporte en curso o una garantía del grupo). No está disponible '
      'para otros pagos y se libera cuando esa operación termina.';

  @override
  Widget build(BuildContext context) {
    if (!aplica(monto)) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        Espacio.s4,
        Espacio.s2,
        Espacio.s4,
        0,
      ),
      child: Text(
        texto,
        style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
      ),
    );
  }
}
