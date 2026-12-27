import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../soporte/tickets/accesos_a_soporte.dart' show rutaMisTickets;
import 'dominio/soporte_abierto.dart';
import 'textos_de_cuenta_suspendida.dart';

/// La puerta a soporte, o nada: cerrada no se muestra apagada ni se explica.
class AyudaDeLaCuenta extends ConsumerWidget {
  const AyudaDeLaCuenta({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (ref.watch(soporteAbiertoProvider).value != true) {
      return const SizedBox.shrink();
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        const TituloDeSeccion(titulo: TextosDeCuentaSuspendida.ayudaTitulo),
        Text(
          TextosDeCuentaSuspendida.ayudaDetalle,
          style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text2),
        ),
        const SizedBox(height: Espacio.s2),
        Boton(
          key: const ValueKey('cuenta-soporte'),
          texto: TextosDeCuentaSuspendida.escribir,
          variante: BotonVariante.secundario,
          expandido: true,
          onPressed: () => context.push(rutaMisTickets),
        ),
        const SizedBox(height: Espacio.s6),
      ],
    );
  }
}
