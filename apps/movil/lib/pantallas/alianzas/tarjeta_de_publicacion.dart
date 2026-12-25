import 'package:aportaya_diseno/atomos/hundido_al_tocar.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/oferta.dart';
import 'foto_de_la_oferta.dart';
import 'marco_de_publicacion.dart';
import 'textos_de_la_tienda.dart';

/// Una oferta en la grilla: la foto cuadrada, el precio primero, el título corto y a cuánto está
/// (o quién la vende, si no se buscó por ubicación). Es una superficie con borde: sin él, una
/// oferta sin foto se perdía en el fondo y no se sabía de quién era cada texto. Toda la tarjeta
/// es **un** toque, que abre la ficha; el comercio se visita desde ahí (dos destinos en 160 dp
/// se tocaban por error). Solo pinta lo que recibe.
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
        ? (IconosDeMarca.rechazado, TextosDeLaTienda.noDisponible)
        : cerca != null
        ? (
            IconosDeMarca.ubicacion,
            TextosDeLaTienda.cerca(cerca.km, cerca.ciudad),
          )
        : (conSocio ? (IconosDeMarca.tienda, o.socioNombre) : null);
    final esquina = accion;
    return Stack(
      // La fila le da a todas el alto de la más alta: la tarjeta lo llena.
      fit: StackFit.passthrough,
      children: [
        HundidoAlTocar(
          child: MergeSemantics(
            child: Semantics(
              button: true,
              child: InkWell(
                key: ValueKey('publicacion-${o.id}'),
                onTap: alTocar,
                borderRadius: BorderRadius.circular(Radios.md),
                child: MarcoDePublicacion(
                  foto: FotoDeLaOferta(
                    url: o.fotos.firstOrNull,
                    etiqueta: null,
                    categoria: o.categoria,
                  ),
                  textos: [
                    Monto(
                      monto: o.precio,
                      moneda: o.moneda,
                      etiqueta: TextosDeLaTienda.precio,
                      estilo: Tipo.titulo2.copyWith(
                        color: t.text,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    Text(
                      o.titulo,
                      maxLines: 2,
                      overflow: TextOverflow.ellipsis,
                      style: Tipo.cuerpoChico.copyWith(color: t.text),
                    ),
                    if (pie case (final icono, final texto)) ...[
                      const SizedBox(height: Espacio.s1),
                      DatoConIcono(icono: icono, texto: texto, lineas: 2),
                    ],
                  ],
                ),
              ),
            ),
          ),
        ),
        if (esquina != null)
          Positioned(top: Espacio.s2, right: Espacio.s2, child: esquina),
      ],
    );
  }
}
