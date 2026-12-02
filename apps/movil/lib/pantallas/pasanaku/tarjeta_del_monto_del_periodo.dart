import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos.dart';

/// El importe del aporte como cifra protagonista. **No se edita**: lo fija el servidor.
/// Antes era un campo editable que ignoraba lo que se escribía en él.
///
/// R3-16: cuando la cifra es el PENDIENTE de una cuota (pago parcial incluido), la etiqueta
/// dice «Te falta pagar» y no se agrega «Lo fija el reglamento» ([nota] nula).
class TarjetaDelMontoDelPeriodo extends StatelessWidget {
  const TarjetaDelMontoDelPeriodo({
    super.key,
    required this.monto,
    required this.moneda,
    this.etiqueta = TextosPasanaku.aporteDelPeriodo,
    this.nota = TextosPasanaku.loFijaElReglamento,
  });

  /// Qué es la cifra, a la vista y para el lector de pantalla.
  final String etiqueta;

  /// La aclaración debajo de la cifra; nula, no se dibuja.
  final String? nota;

  final String monto;

  /// La moneda de la cuota, la que manda el servidor.
  final String moneda;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Tarjeta(
      child: Column(
        children: [
          Text(etiqueta, style: Tipo.cuerpo.copyWith(color: t.text2)),
          const SizedBox(height: Espacio.s2),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Monto(
              monto: monto,
              moneda: moneda,
              etiqueta: etiqueta,
              estilo: Tipo.cifraGrande.copyWith(color: t.text),
            ),
          ),
          if (nota case final n?) ...[
            const SizedBox(height: Espacio.s2),
            Text(
              n,
              textAlign: TextAlign.center,
              style: Tipo.cuerpoChico.copyWith(color: t.text3),
            ),
          ],
        ],
      ),
    );
  }
}
