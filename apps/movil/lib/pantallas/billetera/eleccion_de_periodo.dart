import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_del_extracto.dart';

/// Los dos períodos que se piden casi siempre, sin pasar por el calendario.
class EleccionDePeriodo extends StatelessWidget {
  const EleccionDePeriodo({
    super.key,
    required this.alElegir,
    required this.otrasFechas,
  });
  final ValueChanged<DateTimeRange> alElegir;
  final Widget otrasFechas;

  @override
  Widget build(BuildContext context) {
    final ahora = DateTime.now();
    final hoy = DateTime(ahora.year, ahora.month, ahora.day);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Boton(
          texto: TextosDelExtracto.esteMes,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: () => alElegir(
            DateTimeRange(start: DateTime(hoy.year, hoy.month), end: hoy),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        Boton(
          texto: TextosDelExtracto.mesPasado,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () => alElegir(
            DateTimeRange(
              start: DateTime(hoy.year, hoy.month - 1),
              end: DateTime(hoy.year, hoy.month, 0),
            ),
          ),
        ),
        const SizedBox(height: Espacio.s2),
        otrasFechas,
      ],
    );
  }
}
