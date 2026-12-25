import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/tono.dart';
import '../tokens/tokens.dart';

/// Aviso en la pantalla, con tono. **Persistente y no bloqueante** cuando es una
/// restricción (CU-27): explica, no castiga en silencio.
class Alerta extends StatelessWidget {
  const Alerta({
    super.key,
    required this.titulo,
    this.detalle,
    this.tono = Tono.info,
    this.accion,
  });
  final String titulo;
  final String? detalle;
  final Tono tono;
  final Widget? accion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (fondo, frente) = tono.coloresDe(t);
    final texto = Theme.of(context).textTheme;
    final icono = switch (tono) {
      Tono.ok => IconosDeMarca.estadoOk,
      Tono.aviso => IconosDeMarca.estadoAviso,
      Tono.error => IconosDeMarca.estadoError,
      _ => IconosDeMarca.estadoInfo,
    };
    return Semantics(
      liveRegion: tono == Tono.error,
      child: Container(
        padding: const EdgeInsets.all(Espacio.s4),
        decoration: BoxDecoration(
          color: fondo,
          // Radio de tarjeta (ADR-053): una alerta es una superficie, no un cartel.
          borderRadius: BorderRadius.circular(Radios.lg),
          border: Border.all(
            color: frente.withValues(alpha: 0.3),
            width: Borde.fino,
          ),
        ),
        child: Row(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            // El ícono vive en un círculo tintado: se lee como un sello del tono y,
            // junto con el título, el color nunca es lo único que dice «error» (95.4.6).
            Container(
              width: Espacio.s6,
              height: Espacio.s6,
              alignment: Alignment.center,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                color: frente.withValues(alpha: 0.14),
              ),
              child: Icon(icono, size: Espacio.s4 + Espacio.s1, color: frente),
            ),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    titulo,
                    style: texto.titleSmall?.copyWith(color: frente),
                  ),
                  if (detalle != null)
                    Text(
                      detalle!,
                      style: texto.bodyMedium?.copyWith(color: t.text),
                    ),
                  if (accion != null)
                    Padding(
                      padding: const EdgeInsets.only(top: Espacio.s2),
                      child: accion,
                    ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
