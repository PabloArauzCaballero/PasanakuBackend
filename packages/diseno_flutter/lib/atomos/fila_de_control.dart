import 'package:flutter/material.dart';

import '../tokens/tokens.dart';

/// La fila de una `Casilla` o un `Interruptor`: etiqueta, detalle y el control, como **una
/// sola cosa tocable** de 48 dp, sin `ListTile` de fábrica (H4.S1.M7).
///
/// Es de uso interno del paquete: las pantallas piden `Casilla` o `Interruptor`.
class FilaDeControl extends StatelessWidget {
  const FilaDeControl({
    super.key,
    required this.etiqueta,
    required this.detalle,
    required this.control,
    required this.onTap,
    required this.semantica,
    this.controlAlFinal = false,
  });

  final String etiqueta;
  final String? detalle;
  final Widget control;
  final VoidCallback? onTap;
  final Semantics Function(Widget hijo) semantica;
  final bool controlAlFinal;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    final habilitada = onTap != null;
    final colorTexto = habilitada ? t.text : t.text2;
    final textos = Expanded(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        mainAxisSize: MainAxisSize.min,
        children: [
          Text(etiqueta, style: texto.bodyLarge?.copyWith(color: colorTexto)),
          if (detalle != null)
            Text(detalle!, style: texto.bodyMedium?.copyWith(color: t.text2)),
        ],
      ),
    );
    const separacion = SizedBox(width: Espacio.s3);
    // La tinta del toque se pinta en el `Material` más cercano: dentro de una `Tarjeta`
    // (fondo propio) quedaba tapada y Flutter lo avisa en debug.
    return Material(
      type: MaterialType.transparency,
      child: semantica(
        ExcludeSemantics(
          child: InkWell(
            onTap: onTap,
            borderRadius: BorderRadius.circular(Radios.sm),
            child: ConstrainedBox(
              constraints: const BoxConstraints(minHeight: Tactil.minimo),
              child: Row(
                children: controlAlFinal
                    ? [textos, separacion, control]
                    : [control, separacion, textos],
              ),
            ),
          ),
        ),
      ),
    );
  }
}
