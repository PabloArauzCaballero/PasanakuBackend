import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../proveedores/pagos_de_prueba.dart';
import 'panel_de_prueba.dart';
import 'textos_de_prueba.dart';

/// En Inicio, en un build de prueba: cómo cargar saldo sin pagar un QR. En cualquier otro build no
/// ocupa lugar y el compilador saca el texto.
class AccesoASimularCarga extends ConsumerWidget {
  const AccesoASimularCarga({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    if (!pagosDePruebaCompilados || !ref.watch(pagosDePruebaProvider)) {
      return const SizedBox.shrink();
    }
    return Padding(
      padding: const EdgeInsets.only(top: Espacio.s5),
      child: PanelDePrueba(
        detalle: TextosDePrueba.simularCargaInicio,
        acciones: [
          Boton(
            key: const ValueKey('inicio-simular-carga'),
            texto: TextosDePrueba.simularCarga,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => context.push('/billetera/recargar'),
          ),
        ],
      ),
    );
  }
}
