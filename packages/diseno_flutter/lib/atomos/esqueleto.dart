import 'package:flutter/material.dart';

import '../tokens/tokens.dart';

/// El color de una barra de esqueleto. En claro `surface2` casi no se distingue del
/// fondo (1,02:1, hallazgo de dec3); la barra toma `fieldBorder`, que ya es el
/// contorno de los campos (1,37:1 sobre el fondo, 1,52:1 sobre la tarjeta). En oscuro
/// `surface2` ya se separa (1,25:1) y el destello de `EsqueletoBrillante` se apoya en él.
Color colorDeEsqueleto(BuildContext context) {
  final t = Tokens.of(context);
  return Theme.of(context).brightness == Brightness.dark
      ? t.surface2
      : t.fieldBorder;
}

/// Bloques grises del tamaño del contenido que viene: sin salto de layout.
class Esqueleto extends StatelessWidget {
  const Esqueleto({super.key, this.filas = 3, this.alto = Espacio.s5});
  final int filas;
  final double alto;

  @override
  Widget build(BuildContext context) {
    final anchos = [0.6, 0.9, 0.4, 0.75, 0.5];
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        for (var i = 0; i < filas; i += 1)
          Padding(
            padding: const EdgeInsets.only(bottom: Espacio.s3),
            child: FractionallySizedBox(
              widthFactor: anchos[i % anchos.length],
              child: Container(
                height: alto,
                decoration: BoxDecoration(
                  color: colorDeEsqueleto(context),
                  borderRadius: BorderRadius.circular(Radios.sm),
                ),
              ),
            ),
          ),
      ],
    );
  }
}
