import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../conversaciones/boton_escribir_al_socio.dart';
import '../conversaciones/estado/producto_del_hilo.dart';
import 'dominio/oferta.dart';
import 'hoja_de_compra.dart';
import 'textos_de_la_tienda.dart';

/// Las dos acciones de la ficha, siempre a la vista: escribirle al comercio y comprar con saldo
/// (la única primaria). Con letra grande, el mensaje queda como ícono con su nombre para el
/// lector: así la barra entra en un renglón y no se come la pantalla ni se va al final.
class AccionesDeLaOferta extends StatelessWidget {
  const AccionesDeLaOferta({super.key, required this.oferta});
  final Oferta oferta;

  /// En una ventana ancha dos botones de 600 dp no se leen como botones.
  static const _anchoMaximo = 520.0;

  @override
  Widget build(BuildContext context) {
    final o = oferta;
    final grande = esTextoGrande(context);
    final escribir = BotonEscribirAlSocio(
      key: const ValueKey('ficha-mensaje'),
      socioId: o.socioId,
      producto: productoDe(o),
      primerMensaje: TextosDeLaTienda.primerMensaje(o.titulo),
      variante: BotonVariante.secundario,
      expandido: true,
      soloIcono: grande,
    );
    return Align(
      alignment: Alignment.centerRight,
      heightFactor: 1,
      child: ConstrainedBox(
        constraints: const BoxConstraints(maxWidth: _anchoMaximo),
        child: Row(
          children: [
            if (grande) escribir else Expanded(child: escribir),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Boton(
                key: const ValueKey('tienda-comprar'),
                texto: TextosDeLaTienda.comprar,
                variante: BotonVariante.primario,
                expandido: true,
                onPressed: () => HojaDeCompra.mostrar(context, o),
              ),
            ),
          ],
        ),
      ),
    );
  }
}
