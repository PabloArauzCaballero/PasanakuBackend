import 'package:flutter/material.dart';

import '../tokens/tokens.dart';

/// Parte un importe ya formateado (`Bs 1.240,00`) en lo que se lee primero y los
/// decimales (`,00`), y dibuja los decimales más chicos y en `text2`.
///
/// Solo cambia el aspecto: el texto que se concatena es idéntico al de
/// `formatearMonto`, así que ninguna cifra se pierde ni se redondea.
class TextoDeMonto extends StatelessWidget {
  const TextoDeMonto({
    super.key,
    required this.texto,
    required this.estilo,
    this.colorDeDecimales,
  });

  /// Salida de `formatearMonto`: termina siempre en `,DD`.
  final String texto;
  final TextStyle estilo;

  /// Color de los decimales; por omisión `text2`. Sobre el héroe verde se pasa `heroTexto2`.
  final Color? colorDeDecimales;

  /// Los decimales miden esta fracción del tamaño de la cifra.
  static const double escalaDeDecimales = 0.6;

  @override
  Widget build(BuildContext context) {
    final coma = texto.lastIndexOf(',');
    if (coma < 0) return Text(texto, style: estilo);
    final t = Tokens.of(context);
    final tamano =
        estilo.fontSize ?? DefaultTextStyle.of(context).style.fontSize;
    return Text.rich(
      TextSpan(
        style: estilo,
        children: [
          TextSpan(text: texto.substring(0, coma)),
          TextSpan(
            text: texto.substring(coma),
            style: TextStyle(
              color: colorDeDecimales ?? t.text2,
              fontSize: tamano == null ? null : tamano * escalaDeDecimales,
            ),
          ),
        ],
      ),
    );
  }
}
