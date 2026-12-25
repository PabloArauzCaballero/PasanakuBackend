import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos.dart';
import 'textos_de_duda.dart';

/// El botón de transferir; en duda, el que comprueba esa misma transferencia.
class PieDeTransferir extends StatelessWidget {
  const PieDeTransferir({
    super.key,
    required this.enDuda,
    required this.ocupado,
    required this.motivoDeBloqueo,
    required this.alComprobar,
    required this.alTransferir,
  });

  final bool enDuda;
  final bool ocupado;
  final String? motivoDeBloqueo;
  final VoidCallback alComprobar;
  final VoidCallback alTransferir;

  @override
  Widget build(BuildContext context) => Padding(
    padding: const EdgeInsets.symmetric(vertical: Espacio.s2),
    child: Boton(
      texto: enDuda
          ? TextosDeDuda.comprobarTransferencia
          : TextosBilletera.transferir,
      variante: BotonVariante.primario,
      expandido: true,
      cargando: ocupado,
      motivoDeBloqueo: motivoDeBloqueo,
      onPressed: enDuda
          ? alComprobar
          : motivoDeBloqueo == null
          ? alTransferir
          : null,
    ),
  );
}
