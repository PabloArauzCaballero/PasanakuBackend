import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../dominio/errores.dart';
import 'textos_de_recarga.dart';

/// `AP-CU10-01 LIMITE_EXCEDIDO`: el monto supera lo que permite el nivel de verificación. Además
/// del mensaje, ofrece la salida que lo resuelve de verdad: subir de nivel.
class SalidaPorLimite extends StatelessWidget {
  const SalidaPorLimite({super.key, required this.error});
  final Object error;

  static bool aplica(Object? error) =>
      error is ErrorDeApi && error.codigo == 'AP-CU10-01';

  @override
  Widget build(BuildContext context) {
    if (!aplica(error)) return const SizedBox.shrink();
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s3),
      child: Boton(
        texto: TextosDeRecarga.subirNivel,
        variante: BotonVariante.secundario,
        expandido: true,
        onPressed: () => context.push('/identidad/verificacion-profunda'),
      ),
    );
  }
}
