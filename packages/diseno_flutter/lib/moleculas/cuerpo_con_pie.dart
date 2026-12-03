import 'package:flutter/material.dart';

import '../atomos/texto_grande.dart';

/// El cuerpo desplazable de una pantalla con su pie de acción ([BarraDeAccion]).
///
/// Con el texto en su tamaño habitual, el pie queda fijo abajo (la acción siempre en
/// el mismo lugar). Con el texto agrandado más de 1,3× (UX-M-14), un pie fijo de
/// cuatro renglones se come un cuarto de la pantalla y deja el formulario en una
/// rendija: ahí el pie pasa al final del desplazamiento, como un bloque más. El umbral
/// es el mismo que usa `SelectorSegmentado` para apilar sus opciones.
class CuerpoConPie extends StatelessWidget {
  const CuerpoConPie({
    super.key,
    required this.cuerpo,
    required this.pie,
    this.relleno = EdgeInsets.zero,
  });

  /// Lo que va en el desplazamiento, en orden.
  final List<Widget> cuerpo;

  /// El relleno del desplazamiento (no se aplica al pie).
  final EdgeInsetsGeometry relleno;

  /// La barra de acción (y lo que la acompañe, como un aviso de rechazo).
  final Widget pie;

  /// A partir de esta escala de texto el pie entra al desplazamiento.
  static const double escalaDePieDesplazable = escalaDeTextoGrande;

  /// Si con este contexto el pie va dentro del desplazamiento.
  static bool pieDesplazable(BuildContext context) => esTextoGrande(context);

  @override
  Widget build(BuildContext context) {
    // Sin lista perezosa: con el pie al final, bajar hasta él desmontaría los campos
    // de arriba y se perdería lo escrito (regla 95.3.3). Son formularios, no listas
    // largas.
    final contenido = Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: cuerpo,
    );
    if (pieDesplazable(context)) {
      return SingleChildScrollView(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Padding(padding: relleno, child: contenido),
            pie,
          ],
        ),
      );
    }
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Expanded(
          child: SingleChildScrollView(padding: relleno, child: contenido),
        ),
        pie,
      ],
    );
  }
}
