import 'package:flutter/material.dart';

import '../atomos/tinte.dart';
import '../tokens/tokens.dart';

/// Un dato corto con su ícono delante («A 3 km · La Paz», «Llega en 2 días»): para leer de un
/// vistazo una lista de datos sueltos. El ícono acompaña; el texto lo dice todo.
class DatoConIcono extends StatelessWidget {
  const DatoConIcono({
    super.key,
    required this.icono,
    required this.texto,
    this.lineas,
    this.fuerte = false,
    this.tinte,
  });

  final IconData icono;
  final String texto;

  /// Tope de renglones, con «…». Sin tope, envuelve.
  final int? lineas;

  /// Para el dato que pesa más que los demás.
  final bool fuerte;

  /// El tono del ícono, cuando el dato tiene uno (la categoría).
  final Tinte? tinte;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estilo = Tipo.cuerpoChico.copyWith(
      color: fuerte ? t.text : t.text2,
      fontWeight: fuerte ? FontWeight.w600 : null,
    );
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        // Alto de un renglón: el ícono queda centrado con el primero, también al 200 %.
        SizedBox(
          height: MediaQuery.textScalerOf(
            context,
          ).scale(estilo.fontSize! * estilo.height!),
          child: Icon(
            icono,
            size: Espacio.s4,
            color: tinte?.coloresDe(t).$2 ?? (fuerte ? t.brandTexto : t.text3),
          ),
        ),
        const SizedBox(width: Espacio.s2),
        Expanded(
          child: Text(
            texto,
            maxLines: lineas,
            overflow: lineas == null ? null : TextOverflow.ellipsis,
            style: estilo,
          ),
        ),
      ],
    );
  }
}
