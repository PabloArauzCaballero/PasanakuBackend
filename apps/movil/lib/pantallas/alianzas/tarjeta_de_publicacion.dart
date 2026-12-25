import 'package:aportaya_diseno/atomos/hundido_al_tocar.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/oferta.dart';
import 'foto_de_la_oferta.dart';
import 'textos_de_la_tienda.dart';

/// Una oferta en la grilla: la foto cuadrada, el precio primero, el título corto y a cuánto está
/// (o quién la vende, si no se buscó por ubicación). Sin borde ni sombra: en dos columnas lo que
/// ordena es la foto. Toda la tarjeta es **un** toque, que abre la ficha; el comercio se visita
/// desde ahí (dos destinos en 160 dp se tocaban por error). Solo pinta lo que recibe.
class TarjetaDePublicacion extends StatelessWidget {
  const TarjetaDePublicacion({
    super.key,
    required this.oferta,
    required this.alTocar,
    this.conSocio = true,
    this.accion,
  });

  final Oferta oferta;
  final VoidCallback alTocar;

  /// `false` en la página del propio comercio: no se repite su nombre.
  final bool conSocio;

  /// Lo que va sobre la esquina de la foto (guardar). Es un nodo aparte de la tarjeta.
  final Widget? accion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final o = oferta;
    final cerca = o.cercania;
    final pie = !o.disponible
        ? TextosDeLaTienda.noDisponible
        : cerca != null
        ? TextosDeLaTienda.cerca(cerca.km, cerca.ciudad)
        : (conSocio ? o.socioNombre : null);
    final esquina = accion;
    return Stack(
      children: [
        HundidoAlTocar(
          child: MergeSemantics(
            child: Semantics(
              button: true,
              child: InkWell(
                key: ValueKey('publicacion-${o.id}'),
                onTap: alTocar,
                borderRadius: BorderRadius.circular(Radios.md),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    FotoDeLaOferta(url: o.fotos.firstOrNull, etiqueta: null),
                    const SizedBox(height: Espacio.s2),
                    Monto(
                      monto: o.precio,
                      moneda: o.moneda,
                      etiqueta: TextosDeLaTienda.precio,
                      estilo: Tipo.titulo3.copyWith(color: t.text),
                    ),
                    Text(
                      o.titulo,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: Tipo.cuerpoChico.copyWith(color: t.text),
                    ),
                    if (pie != null)
                      Text(
                        pie,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: Tipo.cuerpoChico.copyWith(color: t.text2),
                      ),
                    const SizedBox(height: Espacio.s1),
                  ],
                ),
              ),
            ),
          ),
        ),
        if (esquina != null)
          Positioned(top: Espacio.s1, right: Espacio.s1, child: esquina),
      ],
    );
  }
}
