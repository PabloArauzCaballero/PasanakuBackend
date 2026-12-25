import 'package:flutter/material.dart';

import '../tokens/tokens.dart';
import 'disco_de_estado.dart';

/// Reparte el lugar de un vacío o un error: dibujo, textos y acción. Con alto justo, el dibujo
/// se achica o se va y los textos se desplazan; **la acción queda siempre a la vista**, porque
/// un «Volver a intentar» cortado deja a la persona sin salida.
class MarcoDeEstado extends StatelessWidget {
  const MarcoDeEstado({
    super.key,
    required this.icono,
    required this.fondo,
    required this.tinta,
    required this.textos,
    this.accion,
  });

  final IconData icono;
  final Color fondo;
  final Color tinta;
  final List<Widget> textos;
  final Widget? accion;

  /// Altos medidos en «renglones»: ya divididos por el tamaño de letra del sistema.
  static const double _altoParaElGrande = Espacio.s7 * 8;
  static const double _altoParaElChico = Espacio.s7 * 4;
  static const double _pantallaParaDibujar = Espacio.s7 * 9;

  /// Lo más que ocupa la acción cuando el alto no alcanza; si es más alta, se desplaza.
  static const double _parteDeLaAccion = 0.75;

  @override
  Widget build(BuildContext context) {
    final escala = MediaQuery.textScalerOf(context).scale(1);
    final pantalla = MediaQuery.sizeOf(context).height / escala;
    return Padding(
      padding: const EdgeInsets.all(Espacio.s5),
      child: LayoutBuilder(
        builder: (context, limites) {
          final alto = (limites.maxHeight + Espacio.s5 * 2) / escala;
          final conDibujo =
              alto >= _altoParaElChico && pantalla >= _pantallaParaDibujar;
          final cuerpo = Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              if (conDibujo) ...[
                DiscoDeEstado(
                  icono: icono,
                  fondo: fondo,
                  tinta: tinta,
                  chico: alto < _altoParaElGrande,
                ),
                const SizedBox(height: Espacio.s4),
              ],
              ...textos,
            ],
          );
          final boton = accion;
          if (!limites.hasBoundedHeight) {
            return Column(
              mainAxisSize: MainAxisSize.min,
              children: [
                cuerpo,
                if (boton != null) ...[
                  const SizedBox(height: Espacio.s4),
                  boton,
                ],
              ],
            );
          }
          return Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              Flexible(
                child: SingleChildScrollView(primary: false, child: cuerpo),
              ),
              if (boton != null) ...[
                const SizedBox(height: Espacio.s4),
                ConstrainedBox(
                  constraints: BoxConstraints(
                    maxHeight: limites.maxHeight * _parteDeLaAccion,
                  ),
                  child: SingleChildScrollView(primary: false, child: boton),
                ),
              ],
            ],
          );
        },
      ),
    );
  }
}
