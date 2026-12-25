import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/widgets.dart';

import '../../navegacion/escritorio/corte.dart';

/// Tarjetas en grilla para la web de escritorio (H7): tantas columnas como entren con un
/// mínimo de [anchoMinimo] cada una, todas del mismo ancho, y cada fila tan alta como su
/// tarjeta más alta para que los bordes no bailen. Con una sola tarjeta, no se estira a
/// todo el ancho: ocupa su columna.
class GrillaDeTarjetas extends StatelessWidget {
  const GrillaDeTarjetas({
    super.key,
    required this.hijos,
    this.anchoMinimo = anchoMinimoDeTarjeta,
  });

  final List<Widget> hijos;
  final double anchoMinimo;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, limites) {
      const hueco = Espacio.s4;
      final columnas = ((limites.maxWidth + hueco) / (anchoMinimo + hueco))
          .floor()
          .clamp(1, 4);
      return Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          for (var i = 0; i < hijos.length; i += columnas)
            Padding(
              padding: const EdgeInsets.only(bottom: hueco),
              child: IntrinsicHeight(
                child: Row(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    for (var j = 0; j < columnas; j++) ...[
                      if (j > 0) const SizedBox(width: hueco),
                      Expanded(
                        child: i + j < hijos.length
                            ? hijos[i + j]
                            : const SizedBox.shrink(),
                      ),
                    ],
                  ],
                ),
              ),
            ),
        ],
      );
    },
  );
}
