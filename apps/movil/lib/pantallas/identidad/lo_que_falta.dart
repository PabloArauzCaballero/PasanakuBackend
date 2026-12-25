import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_verificacion.dart';

/// Qué quería hacer la persona cuando se le pidió la identidad, según la ruta a la que iba; o
/// `null` si no se reconoce (se explica en general, sin adivinar).
String? operacionPedida(String? volver) {
  final camino = volver == null ? null : Uri.tryParse(volver)?.path;
  return switch (camino) {
    '/billetera/recargar' => TextosDeVerificacion.paraCargar,
    '/billetera/pagar' ||
    '/billetera/pagar/confirmar' => TextosDeVerificacion.paraPagar,
    '/billetera/retirar' => TextosDeVerificacion.paraRetirar,
    '/billetera/transferir' => TextosDeVerificacion.paraTransferir,
    '/pasanaku/mi-cuenta-de-cobro' => TextosDeVerificacion.paraTuCuenta,
    _ => null,
  };
}

/// Los pasos que faltan, uno por renglón: la persona sabe qué va a tener que hacer antes de
/// empezar.
class LoQueFalta extends StatelessWidget {
  const LoQueFalta({super.key, required this.pasos});
  final List<String> pasos;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          TextosDeVerificacion.teFalta,
          style: Tipo.etiqueta.copyWith(color: t.text2),
        ),
        for (final paso in pasos)
          Padding(
            padding: const EdgeInsets.only(top: Espacio.s2),
            child: MergeSemantics(
              child: Row(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Icon(
                    IconosDeMarca.circulo,
                    size: Espacio.s4 + Espacio.s1,
                    color: t.text3,
                  ),
                  const SizedBox(width: Espacio.s2),
                  Expanded(
                    child: Text(
                      paso,
                      style: Tipo.cuerpo.copyWith(color: t.text),
                    ),
                  ),
                ],
              ),
            ),
          ),
      ],
    );
  }
}
