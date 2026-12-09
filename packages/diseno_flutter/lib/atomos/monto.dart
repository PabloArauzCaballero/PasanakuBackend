import 'package:flutter/material.dart';

import '../dinero/formatear.dart';
import '../tokens/tokens.dart';
import 'texto_de_monto.dart';

/// El único lugar de la app donde se dibuja dinero: `tabular-nums`, prefijo `Bs`,
/// coma decimal. Recibe el importe **como cadena del contrato** y no lo convierte.
class Monto extends StatelessWidget {
  const Monto({
    super.key,
    required this.monto,
    required this.moneda,
    this.etiqueta,
    this.estilo,
    this.decimalesDiscretos = false,
    this.colorDeDecimales,
  });

  final String monto;
  final String moneda;

  /// Lo que el lector de pantalla dice antes de la cifra («Saldo disponible»).
  final String? etiqueta;
  final TextStyle? estilo;

  /// Decimales más chicos y en `text2` (H4.S1.M3). Solo cambia el aspecto.
  final bool decimalesDiscretos;

  /// Color de los decimales discretos (por omisión `text2`).
  final Color? colorDeDecimales;

  @override
  Widget build(BuildContext context) {
    final texto = formatearMonto(monto: monto, moneda: moneda);
    final base = this.estilo ?? Theme.of(context).textTheme.titleLarge!;
    final estilo = base.copyWith(
      fontFamily: Fuente.display,
      fontFeatures: const [FontFeature.tabularFigures()],
    );
    return Semantics(
      label: montoParaLectura(monto: monto, moneda: moneda, etiqueta: etiqueta),
      excludeSemantics: true,
      child: decimalesDiscretos
          ? TextoDeMonto(
              texto: texto,
              estilo: estilo,
              colorDeDecimales: colorDeDecimales,
            )
          : Text(texto, style: estilo),
    );
  }
}
