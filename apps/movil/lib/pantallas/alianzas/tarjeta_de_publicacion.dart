import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_la_tienda.dart';

/// Una oferta en la lista de la tienda: qué es, de qué aliado, cuánto cuesta y en cuánto
/// llega. Tocarla abre el detalle. Solo pinta lo que recibe.
class TarjetaDePublicacion extends StatelessWidget {
  const TarjetaDePublicacion({
    super.key,
    required this.publicacion,
    required this.alTocar,
  });

  final PublicacionDelCatalogo publicacion;
  final VoidCallback alTocar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = publicacion;
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: Tarjeta(
        key: ValueKey('publicacion-${p.publicacionId}'),
        etiqueta:
            '${p.titulo}. ${TextosDeLaTienda.de(p.aliado.nombre)}. '
            '${TextosDeLaTienda.entrega(p.entregaEstimadaDias)}',
        onTap: alTocar,
        child: Row(
          children: [
            // Sin ícono a la izquierda: era el mismo en cada tarjeta y le quitaba al título
            // el ancho que necesita con letra grande (320 px al 200 % partía las palabras).
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    p.titulo,
                    style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  Text(
                    TextosDeLaTienda.de(p.aliado.nombre),
                    style: Tipo.cuerpoChico.copyWith(color: t.text2),
                  ),
                  const SizedBox(height: Espacio.s1),
                  Monto(
                    monto: p.precio.monto,
                    moneda: p.precio.moneda.value,
                    etiqueta: TextosDeLaTienda.precio,
                    estilo: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  Text(
                    TextosDeLaTienda.entrega(p.entregaEstimadaDias),
                    style: Tipo.cuerpoChico.copyWith(color: t.text3),
                  ),
                ],
              ),
            ),
            Icon(IconosDeMarca.seguir, color: t.text3),
          ],
        ),
      ),
    );
  }
}
