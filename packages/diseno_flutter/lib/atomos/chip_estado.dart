import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/tono.dart';
import '../tokens/tokens.dart';

/// Estado con ícono, nombre y tono: «Al día», «Vencido», «En revisión».
///
/// Nunca se dice solo con color (regla 95.4.6): si no se pasa `icono`, lleva el del tono.
class ChipEstado extends StatelessWidget {
  const ChipEstado({
    super.key,
    required this.texto,
    this.tono = Tono.neutro,
    this.icono,
    this.unaLinea = false,
  });

  final String texto;
  final Tono tono;
  final IconData? icono;

  /// Corta con «…» en una línea. Solo para un contenedor de alto fijo (un carrusel de
  /// tarjetas) donde el texto completo ya viaja en la etiqueta semántica de la tarjeta;
  /// por defecto el estado envuelve y nunca pierde lo que dice.
  final bool unaLinea;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (fondo, frente) = tono.coloresDe(t);
    return Semantics(
      label: 'Estado: $texto',
      excludeSemantics: true,
      child: Container(
        padding: const EdgeInsets.symmetric(
          horizontal: Espacio.s3,
          vertical: Espacio.s1,
        ),
        decoration: BoxDecoration(
          color: fondo,
          borderRadius: BorderRadius.circular(Radios.pill),
          // Un color de estado en una superficie chica lleva relleno y borde (D-12).
          border: Border.all(
            color: frente.withValues(alpha: 0.35),
            width: Borde.fino,
          ),
        ),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(icono ?? _iconoDe(tono), size: Espacio.s4, color: frente),
            const SizedBox(width: Espacio.s2),
            Flexible(
              child: Text(
                texto,
                // Un estado cortado con «…» pierde lo que dice: envuelve en varias líneas.
                maxLines: unaLinea ? 1 : null,
                overflow: unaLinea ? TextOverflow.ellipsis : TextOverflow.clip,
                style: Theme.of(context).textTheme.labelMedium?.copyWith(
                  color: frente,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
          ],
        ),
      ),
    );
  }
}

IconData _iconoDe(Tono tono) => switch (tono) {
  Tono.ok => IconosDeMarca.estadoOk,
  Tono.aviso => IconosDeMarca.estadoAviso,
  Tono.error => IconosDeMarca.estadoError,
  Tono.info => IconosDeMarca.estadoInfo,
  Tono.neutro => IconosDeMarca.estadoNeutro,
  Tono.marca => IconosDeMarca.estadoMarca,
};
