import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/widgets.dart';

import '../acceso_a_rutas.dart';

typedef DestinoDeEscritorio = ({String texto, IconData icono, String ruta});

typedef SeccionDelMenu = ({String titulo, List<DestinoDeEscritorio> destinos});

/// Lo que el menú lateral muestra en escritorio, por sección y siempre a la vista (nunca se
/// pliega: preferencia de Pablo registrada para el backoffice, aplicada acá también).
///
/// **Sin «Inicio».** Al principio se vuelve con el logo; la pantalla de arranque es la
/// billetera y figura como tal (AD1 del plan). Son los destinos de la barra del celular
/// más las acciones de la billetera que en el celular viven en la pantalla (Cargar, Pagar,
/// Retirar): en escritorio sobra lugar para tenerlas a un clic. Crear o unirse a un grupo
/// NO van acá: dependen de los topes (`AccionesDeGrupo`) y la pantalla de grupos ya los
/// ofrece apagados con su motivo.
///
/// Una entrada nueva en la barra del celular (`shell.dart`) se agrega también acá. Es el
/// punto de extensión de la **Tienda** de aliados (#588, `/alianzas/tienda`): esa ruta
/// todavía no existe en `dev`; al mergearse, va como entrada de «Tu plata» con el mismo
/// ícono que en la barra. Las rutas `/alianzas/…` ya se ven en escritorio con el menú
/// (`shell_a_la_vista.dart`) y en columna de lectura (`ancho_por_pagina.dart`).
const seccionesDelMenu = <SeccionDelMenu>[
  (
    titulo: 'Tu plata',
    destinos: [
      (
        texto: 'Billetera',
        icono: IconosDeMarca.billetera,
        ruta: '/billetera/inicio',
      ),
      (
        texto: 'Movimientos',
        icono: IconosDeMarca.movimientos,
        ruta: '/billetera/extracto',
      ),
      (
        texto: 'Cargar saldo',
        icono: IconosDeMarca.recargar,
        ruta: '/billetera/recargar',
      ),
      (
        texto: 'Pagar con QR',
        icono: IconosDeMarca.escanearQr,
        ruta: rutaDePagarConQr,
      ),
      (
        texto: 'Retirar',
        icono: IconosDeMarca.retirar,
        ruta: '/billetera/retirar',
      ),
      (texto: 'Tienda', icono: IconosDeMarca.tienda, ruta: '/alianzas/tienda'),
    ],
  ),
  (
    titulo: 'Tus grupos',
    destinos: [
      (
        texto: 'Mis grupos',
        icono: IconosDeMarca.grupos,
        ruta: '/pasanaku/mi-estado',
      ),
      (
        texto: 'Escanear invitación',
        icono: IconosDeMarca.escanear,
        ruta: '/pasanaku/escanear',
      ),
    ],
  ),
  (
    titulo: 'Tu cuenta',
    destinos: [
      (texto: 'Perfil', icono: IconosDeMarca.perfil, ruta: '/identidad/perfil'),
      (texto: 'Ayuda', icono: IconosDeMarca.ayuda, ruta: '/soporte/ayuda'),
    ],
  ),
];

/// La ruta de casa: el logo vuelve acá.
const rutaDeCasa = '/billetera/inicio';

/// La entrada encendida para [ruta]: la de prefijo más largo; dentro de un grupo sigue
/// encendida «Mis grupos», dentro del perfil, «Perfil».
String? destinoActivo(String ruta) {
  final camino = Uri.parse(ruta).path;
  String? mejor;
  for (final s in seccionesDelMenu) {
    for (final d in s.destinos) {
      final raiz = _raiz(d.ruta);
      final coincide = camino == d.ruta || camino.startsWith(raiz);
      if (coincide && (mejor == null || raiz.length > _raiz(mejor).length)) {
        mejor = d.ruta;
      }
    }
  }
  return mejor;
}

/// La parte de la ruta que comparte todo lo que cuelga de una entrada. Las de la billetera
/// son hojas (`/billetera/extracto`); las demás encienden todo su dominio (`/pasanaku/`).
String _raiz(String ruta) => switch (ruta) {
  '/pasanaku/mi-estado' => '/pasanaku/',
  '/identidad/perfil' => '/identidad/',
  '/soporte/ayuda' => '/soporte/',
  '/billetera/inicio' => '/billetera/',
  _ => ruta,
};
