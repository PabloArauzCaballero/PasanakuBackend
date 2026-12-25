import 'package:aportaya_diseno/atomos/boton_icono.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../conversaciones/boton_de_mensajes.dart';
import 'boton_de_guardar.dart';
import 'dominio/guardados.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// El encabezado de la tienda: el nombre y sus tres accesos (guardados, mensajes y mis compras).
/// Un renglón: lo que manda en esta pantalla son las fotos. Con letra grande, los accesos bajan
/// en vez de partir el título.
class EncabezadoDeLaTienda extends ConsumerWidget {
  const EncabezadoDeLaTienda({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final titulo = Semantics(
      header: true,
      child: Text(
        TextosDeLaTienda.titulo,
        style: Tipo.titulo1.copyWith(color: t.text),
      ),
    );
    final accesos = Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        // Primero y contra la derecha: aparece recién con el catálogo y, así, no corre a los
        // otros dos justo cuando se los está por tocar.
        if (ref.watch(hayGuardadosProvider)) ...[
          BotonIcono(
            key: const ValueKey('tienda-guardados'),
            icono: iconoDeGuardar,
            etiqueta: TextosDeLaTienda.guardados,
            onPressed: () => context.push(rutaDeGuardados),
          ),
          const SizedBox(width: Espacio.s2),
        ],
        const BotonDeMensajes(),
        const SizedBox(width: Espacio.s2),
        BotonIcono(
          key: const ValueKey('tienda-mis-compras'),
          icono: IconosDeMarca.comprobante,
          etiqueta: TextosDeMisCompras.abrir,
          onPressed: () => context.push(rutaDeMisCompras),
        ),
      ],
    );
    return Padding(
      padding: const EdgeInsets.fromLTRB(
        Espacio.s4,
        Espacio.s2,
        Espacio.s4,
        Espacio.s1,
      ),
      child: esTextoGrande(context)
          ? Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                titulo,
                const SizedBox(height: Espacio.s2),
                Align(alignment: Alignment.centerRight, child: accesos),
              ],
            )
          : Row(
              children: [
                Expanded(child: titulo),
                accesos,
              ],
            ),
    );
  }
}
