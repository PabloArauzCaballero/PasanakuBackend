import 'package:aportaya_diseno/atomos/campo.dart';
import 'package:aportaya_diseno/atomos/campo_monto_grande.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu11_cuenta_de_retiro.dart';
import '../../proveedores/sesion.dart';
import 'tarjeta_de_cuenta_destino.dart';
import 'textos.dart';

/// El monto y el destino del retiro: con cuenta conocida sale enmascarada; sin ella se pide el identificador.
class CamposDelRetiro extends ConsumerWidget {
  const CamposDelRetiro({
    super.key,
    required this.cuenta,
    required this.alCambiarMonto,
    required this.alCambiarDestino,
  });

  final CuentaDeRetiro? cuenta;
  final ValueChanged<String?> alCambiarMonto;
  final ValueChanged<String> alCambiarDestino;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const SizedBox(height: Espacio.s5),
        CampoMontoGrande(
          etiqueta: TextosBilletera.montoARetirar,
          tecladoPropio: true,
          onChanged: alCambiarMonto,
        ),
        const SizedBox(height: Espacio.s6),
        if (cuenta != null) ...[
          TarjetaDeCuentaDestino(
            cuenta: cuenta!,
            ahora: ref.watch(relojDeSesionProvider)(),
          ),
          const SizedBox(height: Espacio.s3),
        ] else
          Tarjeta(
            child: Campo(
              etiqueta: TextosBilletera.cuentaDestino,
              ayuda: TextosBilletera.ayudaCuentaDestino,
              onChanged: alCambiarDestino,
            ),
          ),
      ],
    );
  }
}
