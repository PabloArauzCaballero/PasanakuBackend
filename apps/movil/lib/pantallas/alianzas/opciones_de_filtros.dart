import 'package:flutter/material.dart';

import 'dominio/filtros_de_la_tienda.dart';
import 'textos_de_filtros.dart';

/// Las opciones cerradas de la hoja de filtros: qué se puede elegir y cómo se lee.
abstract final class OpcionesDeFiltros {
  static const diasDeEntrega = [1, 3, 7, 15];
  static const estrellasMinimas = [3, 4, 5];

  static List<({int? clave, String texto, IconData icono})> entrega() => [
    (
      clave: null,
      texto: TextosDeFiltros.cualquiera,
      icono: Icons.all_inclusive,
    ),
    for (final d in diasDeEntrega)
      (
        clave: d,
        texto: TextosDeFiltros.hastaDias(d),
        icono: Icons.local_shipping_outlined,
      ),
  ];

  static List<({int? clave, String texto, IconData icono})> calificacion() => [
    (
      clave: null,
      texto: TextosDeFiltros.cualquiera,
      icono: Icons.all_inclusive,
    ),
    for (final n in estrellasMinimas)
      (
        clave: n,
        texto: TextosDeFiltros.desdeEstrellas(n),
        icono: Icons.star_outline,
      ),
  ];

  static String textoDe(OrdenDeLaTienda o) => switch (o) {
    OrdenDeLaTienda.recientes => TextosDeFiltros.recientes,
    OrdenDeLaTienda.precioAsc => TextosDeFiltros.precioAsc,
    OrdenDeLaTienda.precioDesc => TextosDeFiltros.precioDesc,
    OrdenDeLaTienda.mejorCalificados => TextosDeFiltros.mejorCalificados,
  };

  static List<({OrdenDeLaTienda clave, String texto, IconData icono})>
  orden() => [
    for (final o in OrdenDeLaTienda.values)
      (
        clave: o,
        texto: textoDe(o),
        icono: switch (o) {
          OrdenDeLaTienda.recientes => Icons.schedule,
          OrdenDeLaTienda.precioAsc => Icons.arrow_upward,
          OrdenDeLaTienda.precioDesc => Icons.arrow_downward,
          OrdenDeLaTienda.mejorCalificados => Icons.star_outline,
        },
      ),
  ];
}
