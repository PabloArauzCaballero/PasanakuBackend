import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/material.dart';

import 'dominio/filtros_de_la_tienda.dart';
import 'textos_de_filtros.dart';

/// Las opciones cerradas de la hoja de filtros: qué se puede elegir y cómo se lee.
abstract final class OpcionesDeFiltros {
  static const diasDeEntrega = [1, 3, 7, 15];
  static const estrellasMinimas = [3, 4, 5];
  static const radiosEnKm = [2, 5, 10, 25, 50];

  static List<({int? clave, String texto, IconData icono})> entrega() => [
    (
      clave: null,
      texto: TextosDeFiltros.cualquiera,
      icono: IconosDeMarca.sinLimite,
    ),
    for (final d in diasDeEntrega)
      (
        clave: d,
        texto: TextosDeFiltros.hastaDias(d),
        icono: IconosDeMarca.envio,
      ),
  ];

  static List<({int? clave, String texto, IconData icono})> calificacion() => [
    (
      clave: null,
      texto: TextosDeFiltros.cualquiera,
      icono: IconosDeMarca.sinLimite,
    ),
    for (final n in estrellasMinimas)
      (
        clave: n,
        texto: TextosDeFiltros.desdeEstrellas(n),
        icono: IconosDeMarca.estrella,
      ),
  ];

  static String textoDe(OrdenDeLaTienda o) => switch (o) {
    OrdenDeLaTienda.recientes => TextosDeFiltros.recientes,
    OrdenDeLaTienda.precioAsc => TextosDeFiltros.precioAsc,
    OrdenDeLaTienda.precioDesc => TextosDeFiltros.precioDesc,
    OrdenDeLaTienda.mejorCalificados => TextosDeFiltros.mejorCalificados,
    OrdenDeLaTienda.cercania => TextosDeFiltros.masCerca,
  };

  static List<({OrdenDeLaTienda clave, String texto, IconData icono})> orden({
    required bool conZona,
  }) => [
    for (final o in OrdenDeLaTienda.values)
      if (conZona || o != OrdenDeLaTienda.cercania)
        (
          clave: o,
          texto: textoDe(o),
          icono: switch (o) {
            OrdenDeLaTienda.recientes => IconosDeMarca.reloj,
            OrdenDeLaTienda.precioAsc => IconosDeMarca.subir,
            OrdenDeLaTienda.precioDesc => IconosDeMarca.bajar,
            OrdenDeLaTienda.mejorCalificados => IconosDeMarca.estrella,
            OrdenDeLaTienda.cercania => IconosDeMarca.ubicacion,
          },
        ),
  ];
}
