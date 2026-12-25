import 'package:aportaya_diseno/moleculas/reloj_de_plazo.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'tarjeta_del_expediente.dart';

/// Hasta cuándo puede responder, con la hora: es lo más importante de la pantalla. Un renglón por
/// dato, para que entre en 320 px con la letra al doble ([RelojDePlazo] los pone al costado).
class PlazoDelCaso extends StatelessWidget {
  const PlazoDelCaso({
    super.key,
    required this.etiqueta,
    required this.vence,
    required this.ahora,
  });
  final String etiqueta;
  final DateTime vence;

  /// Se pasa desde afuera para que la prueba sea determinista.
  final DateTime ahora;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return MergeSemantics(
      child: Panel(
        destacado: true,
        hijo: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(etiqueta, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
            Text(
              fechaDelCaso(vence),
              style: Tipo.titulo3.copyWith(color: t.text),
            ),
            Text(
              RelojDePlazo.restante(vence, ahora),
              style: Tipo.cuerpoFuerte.copyWith(color: t.text),
            ),
          ],
        ),
      ),
    );
  }
}
