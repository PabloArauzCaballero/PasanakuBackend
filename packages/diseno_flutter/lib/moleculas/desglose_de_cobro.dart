import 'package:flutter/material.dart';

import '../atomos/monto.dart';
import '../atomos/texto_grande.dart';
import '../tokens/tokens.dart';

/// Bruto, comisión, descuento y neto en filas, con el total separado (D-19).
class DesgloseDeCobro extends StatelessWidget {
  const DesgloseDeCobro({
    super.key,
    required this.lineas,
    required this.neto,
    required this.moneda,
    this.nota,
  });

  /// `(concepto, monto)`; un descuento va con signo negativo, una comisión también.
  final List<({String concepto, String monto})> lineas;
  final String neto;
  final String moneda;
  final String? nota;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    return Container(
      padding: const EdgeInsets.all(Espacio.s4),
      decoration: BoxDecoration(
        color: t.surface,
        borderRadius: BorderRadius.circular(Radios.lg),
        border: Border.all(color: t.border, width: Borde.fino),
      ),
      child: Column(
        children: [
          for (final l in lineas)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: Espacio.s1),
              child: _Renglon(
                concepto: l.concepto,
                monto: l.monto,
                moneda: moneda,
                estiloDelConcepto: texto.bodyMedium?.copyWith(color: t.text2),
                estiloDelMonto: texto.bodyMedium?.copyWith(color: t.text),
              ),
            ),
          Divider(color: t.border, height: Espacio.s4),
          _Renglon(
            concepto: 'Neto',
            monto: neto,
            moneda: moneda,
            estiloDelConcepto: texto.titleMedium?.copyWith(color: t.text),
            estiloDelMonto: texto.headlineSmall?.copyWith(
              color: t.text,
              fontWeight: FontWeight.w700,
            ),
          ),
          if (nota != null) ...[
            const SizedBox(height: Espacio.s2),
            Text(nota!, style: texto.bodySmall?.copyWith(color: t.text3)),
          ],
        ],
      ),
    );
  }
}

/// Concepto e importe. Con letra grande van uno arriba del otro: al 200 % no entraban en un
/// renglón, y un importe ni se achica ni se corta.
class _Renglon extends StatelessWidget {
  const _Renglon({
    required this.concepto,
    required this.monto,
    required this.moneda,
    required this.estiloDelConcepto,
    required this.estiloDelMonto,
  });

  final String concepto;
  final String monto;
  final String moneda;
  final TextStyle? estiloDelConcepto;
  final TextStyle? estiloDelMonto;

  @override
  Widget build(BuildContext context) {
    final nombre = Text(concepto, style: estiloDelConcepto);
    final importe = Monto(
      monto: monto,
      moneda: moneda,
      etiqueta: concepto,
      estilo: estiloDelMonto,
    );
    if (esTextoGrande(context)) {
      return SizedBox(
        width: double.infinity,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [nombre, importe],
        ),
      );
    }
    return Row(
      children: [
        Expanded(child: nombre),
        const SizedBox(width: Espacio.s2),
        importe,
      ],
    );
  }
}
