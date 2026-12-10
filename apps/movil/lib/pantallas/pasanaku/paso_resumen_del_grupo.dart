import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'crear_grupo_textos.dart';
import 'selector_de_etapa_minima.dart';

/// Tercer paso de «Crear grupo»: el aporte como protagonista, el resumen y la etapa mínima.
/// Solo pinta lo que recibe; no calcula nada.
class PasoResumenDelGrupo extends StatelessWidget {
  const PasoResumenDelGrupo({
    super.key,
    required this.monto,
    required this.resumen,
  });

  /// Importe del contrato tal cual (sin `double`); nulo si todavía no se escribió.
  final String? monto;

  /// Nulo si el importe no se puede formatear: no se dibuja a medias.
  final String? resumen;

  @override
  Widget build(BuildContext context) {
    final monto = this.monto;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        if (resumen != null && monto != null) ...[
          Text(
            TextosCrearGrupo.aportePorPeriodo,
            style: Tipo.cuerpoChico.copyWith(color: Tokens.of(context).text2),
          ),
          Monto(
            monto: monto,
            moneda: 'BOB',
            etiqueta: TextosCrearGrupo.aportePorPeriodo,
            estilo: Tipo.titulo1.copyWith(color: Tokens.of(context).text),
          ),
          const SizedBox(height: Espacio.s5),
        ],
        if (resumen != null) ...[
          Alerta(titulo: TextosCrearGrupo.resumenTitulo, detalle: resumen!),
          const SizedBox(height: Espacio.s5),
        ],
        const SelectorDeEtapaMinima(),
      ],
    );
  }
}
