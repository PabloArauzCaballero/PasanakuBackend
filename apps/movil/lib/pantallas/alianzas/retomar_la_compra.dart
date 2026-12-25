import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import 'dominio/revisar_compra_en_duda.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// Una compra que no terminó se retoma desde la oferta. Se ofrece solo si este teléfono guarda su
/// clave: sin ella sería otra compra.
class RetomarLaCompra extends ConsumerWidget {
  const RetomarLaCompra({super.key, required this.publicacionId});
  final String publicacionId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (ref.watch(compraRetomableProvider(publicacionId)).value != true) {
      return const SizedBox.shrink();
    }
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s4),
      child: Alerta(
        titulo: TextosDeMisCompras.retomarDetalle,
        tono: Tono.aviso,
        accion: Boton(
          key: const ValueKey('compra-retomar'),
          texto: TextosDeMisCompras.retomar,
          onPressed: () => context.push(rutaDeLaPublicacion(publicacionId)),
        ),
      ),
    );
  }
}
