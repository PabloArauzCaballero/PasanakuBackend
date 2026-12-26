import 'dart:async';

import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';

import '../atomos/hundido_al_tocar.dart';
import '../tokens/tokens.dart';
import 'alcance_haptica.dart';

/// Grilla 3×4 para montos y PIN: dígitos, coma y borrar. Teclas circulares de ≥ 48 dp
/// (la tecla es un círculo de `Tactil.minimo + s3` y el área de toque es toda la celda).
/// Cada toque emite el háptico de selección de la app (`AlcanceHaptica`), si hay uno.
class TecladoNumerico extends StatelessWidget {
  const TecladoNumerico({
    super.key,
    required this.onTecla,
    required this.onBorrar,
    this.conComa = true,
  });
  final ValueChanged<String> onTecla;
  final VoidCallback onBorrar;
  final bool conComa;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    Widget tecla(
      String? v, {
      IconData? icono,
      String? etiqueta,
      VoidCallback? onTap,
    }) => Expanded(
      child: Semantics(
        button: v != null || icono != null,
        label: etiqueta ?? v,
        excludeSemantics: true,
        child: HundidoAlTocar(
          activo: v != null || icono != null,
          child: InkWell(
            onTap: v == null && icono == null
                ? null
                : () {
                    unawaited(AlcanceHaptica.maybeOf(context)?.seleccion());
                    (onTap ?? () => onTecla(v!))();
                  },
            customBorder: const CircleBorder(),
            child: Container(
              height: Tactil.minimo + Espacio.s3,
              margin: const EdgeInsets.all(Espacio.s1),
              alignment: Alignment.center,
              decoration: BoxDecoration(
                color: v == null && icono == null
                    ? Colors.transparent
                    : t.surface,
                // La tecla se despega del fondo: con `surface2` valía 1,02:1.
                border: v == null && icono == null
                    ? null
                    : Border.all(color: t.fieldBorder, width: Borde.fino),
                shape: BoxShape.circle,
              ),
              child: icono != null
                  ? Icon(icono, color: t.text)
                  : Text(
                      v ?? '',
                      style: texto.headlineSmall?.copyWith(
                        fontFamily: Fuente.display,
                        color: t.text,
                      ),
                    ),
            ),
          ),
        ),
      ),
    );
    return Column(
      children: [
        for (final fila in const [
          ['1', '2', '3'],
          ['4', '5', '6'],
          ['7', '8', '9'],
        ])
          Row(children: [for (final v in fila) tecla(v)]),
        Row(
          children: [
            conComa ? tecla(',', etiqueta: 'coma decimal') : tecla(null),
            tecla('0'),
            tecla(
              null,
              icono: IconosDeMarca.borrarTecla,
              etiqueta: 'Borrar',
              onTap: onBorrar,
            ),
          ],
        ),
      ],
    );
  }
}
