import 'package:flutter/material.dart';

import '../tokens/tokens.dart';
import 'tinte.dart';

/// Un ícono en un disco de tono suave: encabeza una fila o un grupo y dice de qué tipo es.
/// Es adorno para el lector de pantalla: el texto de al lado lo nombra.
class IconoEnDisco extends StatelessWidget {
  const IconoEnDisco({
    super.key,
    required this.icono,
    this.tinte = Tinte.marca,
    this.tamano = Espacio.s7 - Espacio.s2,
  });

  final IconData icono;
  final Tinte tinte;
  final double tamano;

  @override
  Widget build(BuildContext context) {
    final (fondo, tinta) = tinte.coloresDe(Tokens.of(context));
    return ExcludeSemantics(
      child: Container(
        width: tamano,
        height: tamano,
        decoration: BoxDecoration(color: fondo, shape: BoxShape.circle),
        child: Icon(icono, size: tamano / 2, color: tinta),
      ),
    );
  }
}
