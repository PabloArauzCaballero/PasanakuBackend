import 'package:flutter/material.dart';

import '../../atomos/iconos_de_marca.dart';

import '../../atomos/boton_icono.dart';
import '../../tokens/tokens.dart';

/// Lo que se ve mientras se graba: la duración, la pista para cancelar y un botón
/// explícito para cancelar (el de enviar es el mismo micrófono de la barra), para
/// quien no puede mantener apretado o usa lector de pantalla.
class GrabacionEnCurso extends StatelessWidget {
  const GrabacionEnCurso({
    super.key,
    required this.duracion,
    required this.onCancelar,
    this.cancelando = false,
  });

  /// «0:42 de 5:00».
  final String duracion;
  final VoidCallback onCancelar;

  /// El dedo ya pasó el umbral de deslizar: al soltar se descarta.
  final bool cancelando;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final texto = Theme.of(context).textTheme;
    return Row(
      children: [
        BotonIcono(
          icono: IconosDeMarca.eliminar,
          etiqueta: 'Cancelar grabación',
          onPressed: onCancelar,
        ),
        const SizedBox(width: Espacio.s2),
        Icon(IconosDeMarca.microfono, color: t.errTexto, size: Espacio.s5),
        const SizedBox(width: Espacio.s1),
        Semantics(
          liveRegion: true,
          label: 'Grabando, $duracion',
          excludeSemantics: true,
          child: Text(
            duracion,
            style: texto.bodyMedium?.copyWith(color: t.text),
          ),
        ),
        const SizedBox(width: Espacio.s2),
        Expanded(
          child: Text(
            cancelando ? 'Soltá para cancelar' : '‹ Deslizá para cancelar',
            maxLines: 1,
            overflow: TextOverflow.ellipsis,
            style: texto.bodySmall?.copyWith(
              color: cancelando ? t.errTexto : t.text3,
            ),
          ),
        ),
      ],
    );
  }
}
