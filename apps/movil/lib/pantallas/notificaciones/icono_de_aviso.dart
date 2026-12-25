import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:flutter/widgets.dart';

/// El ícono de un aviso según a dónde lleva: se sabe de qué trata antes de leerlo. Un aviso
/// informativo, o una ruta que no se conoce, lleva la campana.
IconData iconoDeAviso(String? ruta) {
  final seccion = Uri.tryParse(ruta ?? '')?.pathSegments.firstOrNull;
  return switch (seccion) {
    'billetera' => IconosDeMarca.billetera,
    'pasanaku' => IconosDeMarca.grupos,
    'alianzas' => IconosDeMarca.tienda,
    'conversaciones' => IconosDeMarca.chat,
    'identidad' => IconosDeMarca.escudo,
    'soporte' => IconosDeMarca.ayuda,
    _ => IconosDeMarca.avisos,
  };
}
