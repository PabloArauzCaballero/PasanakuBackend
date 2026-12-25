import 'package:flutter/material.dart';

import '../tokens/tokens.dart';
import 'icono_en_disco.dart';

/// Número de cuenta enmascarado: últimos cuatro, en pantalla y en el lector.
class CuentaEnmascarada extends StatelessWidget {
  const CuentaEnmascarada({
    super.key,
    required this.numero,
    this.banco,
    this.icono,
  });
  final String numero;
  final String? banco;

  /// Delante del texto, en un disco («banco», «billetera»). Sin él, solo el texto.
  final IconData? icono;

  static String enmascarar(String numero) {
    final limpio = numero.replaceAll(RegExp(r'\s'), '');
    final ultimos = limpio.length >= 4
        ? limpio.substring(limpio.length - 4)
        : limpio;
    return '•••• $ultimos';
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = enmascarar(numero);
    final simbolo = icono;
    // Espacio duro solo al pintar: los puntos y los dígitos nunca quedan en dos renglones.
    final junto = texto.replaceAll(' ', '\u00A0');
    final cuenta = Text(
      banco == null ? junto : '$banco · $junto',
      style: Theme.of(context).textTheme.bodyMedium?.copyWith(
        fontFamily: Fuente.display,
        color: t.text,
      ),
    );
    return Semantics(
      label:
          '${banco ?? 'Cuenta'} terminada en ${texto.substring(texto.length - 4)}',
      excludeSemantics: true,
      child: simbolo == null
          ? cuenta
          : Row(
              children: [
                IconoEnDisco(icono: simbolo),
                const SizedBox(width: Espacio.s3),
                Expanded(child: cuenta),
              ],
            ),
    );
  }
}
