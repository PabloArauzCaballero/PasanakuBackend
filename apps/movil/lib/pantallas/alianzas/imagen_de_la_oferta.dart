import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_la_tienda.dart';

/// La imagen de una oferta, con alto fijo (no empuja el contenido al cargar) y respaldo si
/// no hay imagen o no se puede bajar (regla 95.4.5). Las de demostración apuntan a un
/// dominio `.invalid` a propósito: en TEST siempre se ve el respaldo.
class ImagenDeLaOferta extends StatelessWidget {
  const ImagenDeLaOferta({super.key, required this.url});
  final String? url;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final respaldo = ColoredBox(
      color: t.surface2,
      child: Center(
        child: Icon(IconosDeMarca.tienda, color: t.text3, size: Espacio.s7),
      ),
    );
    final direccion = url;
    return Semantics(
      container: true,
      image: true,
      label: TextosDeLaTienda.imagenDe,
      child: ClipRRect(
        borderRadius: BorderRadius.circular(Radios.lg),
        child: AspectRatio(
          aspectRatio: 16 / 9,
          child: direccion == null
              ? respaldo
              : Image.network(
                  direccion,
                  fit: BoxFit.cover,
                  excludeFromSemantics: true,
                  errorBuilder: (_, _, _) => respaldo,
                ),
        ),
      ),
    );
  }
}
