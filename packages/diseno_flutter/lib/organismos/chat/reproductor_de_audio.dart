import 'package:flutter/material.dart';

import '../../atomos/iconos_de_marca.dart';

import '../../atomos/boton_icono.dart';
import '../../tokens/tokens.dart';

/// El audio dentro de una burbuja. Tonto: quien lo usa sabe reproducir y le pasa
/// el [avance] (0 a 1), lo [transcurrido] y la [duracion] ya formateados.
class ReproductorDeAudio extends StatelessWidget {
  const ReproductorDeAudio({
    super.key,
    required this.duracion,
    required this.onAlternar,
    this.reproduciendo = false,
    this.cargando = false,
    this.avance = 0,
    this.transcurrido = '0:00',
  });

  final String duracion;
  final VoidCallback? onAlternar;
  final bool reproduciendo;
  final bool cargando;
  final double avance;
  final String transcurrido;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme.bodySmall;
    final etiqueta = reproduciendo
        ? 'Pausar audio de $duracion'
        : 'Reproducir audio de $duracion';
    return Row(
      mainAxisSize: MainAxisSize.min,
      children: [
        BotonIcono(
          icono: reproduciendo ? IconosDeMarca.pausar : IconosDeMarca.escuchar,
          etiqueta: etiqueta,
          onPressed: cargando ? null : onAlternar,
        ),
        const SizedBox(width: Espacio.s2),
        Flexible(
          child: Semantics(
            label: 'Avance $transcurrido de $duracion',
            excludeSemantics: true,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                SizedBox(
                  width: Espacio.s7 * 3,
                  child: LinearProgressIndicator(
                    value: cargando ? null : avance.clamp(0, 1),
                    backgroundColor: t.border,
                    color: t.brand,
                    borderRadius: BorderRadius.circular(Radios.pill),
                  ),
                ),
                const SizedBox(height: Espacio.s1),
                Text(
                  '$transcurrido / $duracion',
                  style: texto?.copyWith(color: t.text2),
                ),
              ],
            ),
          ),
        ),
      ],
    );
  }
}
