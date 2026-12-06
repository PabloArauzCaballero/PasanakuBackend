import 'package:aportaya_cliente_publicidad/aportaya_cliente_publicidad.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/estrellas.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'imagen_de_la_oferta.dart';
import 'textos_de_la_tienda.dart';
import 'textos_del_socio.dart';

/// Una oferta en la tienda (H1.S5.M3): imagen con respaldo, título, estrellas, precio (la
/// cadena del contrato, nunca un double), la entrega y el comercio, que se toca aparte para
/// ir a su página. Tocar la tarjeta abre el detalle. Solo pinta lo que recibe.
class TarjetaDePublicacion extends StatelessWidget {
  const TarjetaDePublicacion({
    super.key,
    required this.publicacion,
    required this.alTocar,
    this.alTocarSocio,
  });

  final PublicacionDelCatalogo publicacion;
  final VoidCallback alTocar;

  /// `null` en la página del propio socio (ya estás ahí).
  final VoidCallback? alTocarSocio;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final p = publicacion;
    final calificacion = p.calificacion;
    final alSocio = alTocarSocio;
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: Tarjeta(
        key: ValueKey('publicacion-${p.publicacionId}'),
        etiqueta:
            '${p.titulo}. ${TextosDeLaTienda.de(p.aliado.nombre)}. '
            '${TextosDeLaTienda.entrega(p.entregaEstimadaDias)}',
        onTap: alTocar,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            ImagenDeLaOferta(url: p.imagenUrl),
            const SizedBox(height: Espacio.s3),
            Text(p.titulo, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
            if (calificacion != null) ...[
              const SizedBox(height: Espacio.s1),
              Estrellas(
                promedio: calificacion.promedio,
                cantidad: calificacion.cantidad,
                compacta: true,
              ),
            ],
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
            if (alSocio == null)
              Text(
                TextosDeLaTienda.de(p.aliado.nombre),
                style: Tipo.cuerpoChico.copyWith(color: t.text2),
              )
            else
              // Nodo propio: el comercio se toca aparte de la tarjeta (otro destino).
              Semantics(
                container: true,
                label: TextosDelSocio.verComercio(p.aliado.nombre),
                excludeSemantics: true,
                button: true,
                onTap: alSocio,
                child: Boton(
                  key: ValueKey('publicacion-socio-${p.publicacionId}'),
                  texto: TextosDeLaTienda.de(p.aliado.nombre),
                  variante: BotonVariante.enlace,
                  onPressed: alSocio,
                ),
              ),
          ],
        ),
      ),
    );
  }
}
