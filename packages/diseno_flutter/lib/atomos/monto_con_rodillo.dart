import 'package:flutter/material.dart';

import '../dinero/formatear.dart';
import '../tokens/tokens.dart';
import 'movimiento.dart';

/// El importe con un rodillo de dígitos: cuando cambia, solo giran los dígitos que
/// cambiaron (cada uno sube 40 % de su alto y se funde). Distinto de `MontoQueSube`,
/// que cuenta de un valor al otro: acá el valor nuevo ya está, y el rodillo avisa
/// *qué* cambió.
///
/// Reglas de dinero (las mismas de `MontoQueSube`): la primera vez no anima, con
/// «reducir movimiento» aparece directo, el lector de pantalla recibe siempre el
/// valor final y el texto es exactamente el de `formatearMonto`.
class MontoConRodillo extends StatelessWidget {
  const MontoConRodillo({
    super.key,
    required this.monto,
    required this.moneda,
    this.etiqueta,
    this.estilo,
  });

  final String monto;
  final String moneda;
  final String? etiqueta;
  final TextStyle? estilo;

  @override
  Widget build(BuildContext context) {
    final texto = formatearMonto(monto: monto, moneda: moneda);
    final base = estilo ?? Theme.of(context).textTheme.titleLarge!;
    final estiloFinal = base.copyWith(
      fontFamily: Fuente.display,
      fontFeatures: const [FontFeature.tabularFigures()],
    );
    final quieto = reducirMovimiento(context);
    return Semantics(
      label: montoParaLectura(monto: monto, moneda: moneda, etiqueta: etiqueta),
      excludeSemantics: true,
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          for (var i = 0; i < texto.length; i += 1)
            quieto
                ? Text(texto[i], style: estiloFinal)
                : AnimatedSwitcher(
                    duration: Movimiento.entrada,
                    switchInCurve: Movimiento.llega,
                    transitionBuilder: (hijo, animacion) => FadeTransition(
                      opacity: animacion,
                      child: SlideTransition(
                        position: Tween<Offset>(
                          begin: const Offset(0, 0.4),
                          end: Offset.zero,
                        ).animate(animacion),
                        child: hijo,
                      ),
                    ),
                    child: Text(
                      texto[i],
                      // La clave incluye la posición desde la derecha: un dígito
                      // que no cambió conserva su clave y no gira.
                      key: ValueKey('${texto.length - i}:${texto[i]}'),
                      style: estiloFinal,
                    ),
                  ),
        ],
      ),
    );
  }
}
