import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'dominio/compra.dart';
import 'fila_de_mi_compra.dart';
import 'hoja_de_calificar.dart';
import 'rutas_de_la_tienda.dart';
import 'textos_de_mis_compras.dart';

/// Una compra de la lista con **su** paso siguiente al pie, dentro de la misma tarjeta: retirarla,
/// calificarla, o saber que ya se calificó. Una compra sin nada pendiente no lleva pie.
class TarjetaDeMiCompra extends StatelessWidget {
  const TarjetaDeMiCompra(this.compra, {super.key});
  final Compra compra;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = compra;
    void abrir() => context.push(rutaDeMiCompra(c.id));
    final pie = c.puedeRetirar && c.cancelable
        ? Boton(
            key: ValueKey('compra-retirar-${c.id}'),
            texto: TextosDeMisCompras.comoRetirarla,
            icono: IconosDeMarca.qr,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: abrir,
          )
        : c.calificable
        ? Boton(
            key: ValueKey('compra-calificar-${c.id}'),
            texto: TextosDeMisCompras.calificar,
            icono: IconosDeMarca.estrella,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => HojaDeCalificar.mostrar(context, c.base),
          )
        : c.base.resenaId != null
        ? const DatoConIcono(
            icono: IconosDeMarca.listo,
            texto: TextosDeMisCompras.yaCalificaste,
          )
        : null;
    return Tarjeta(
      relleno: false,
      nivel: NivelDeTarjeta.plana,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Material(
            type: MaterialType.transparency,
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: Espacio.s3),
              child: FilaDeMiCompra(compra: c, alTocar: abrir),
            ),
          ),
          if (pie != null) ...[
            Divider(height: Borde.fino, color: t.border),
            Padding(padding: const EdgeInsets.all(Espacio.s3), child: pie),
          ],
        ],
      ),
    );
  }
}
