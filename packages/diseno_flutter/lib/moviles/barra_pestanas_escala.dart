part of 'barra_pestanas.dart';

/// UX-M-14: con texto grande, las etiquetas crecen todas por igual hasta donde la
/// más larga («Movimientos») entra en su columna. Antes cada una se achicaba sola
/// con `FittedBox` y al 200 % quedaban de tamaños distintos en la misma barra.
double escalaDeEtiquetasDePestanas({
  required List<String> textos,
  required double anchoDeColumna,
  required TextDirection direccion,
}) {
  var limite = double.infinity;
  for (final texto in textos) {
    final medida = TextPainter(
      text: TextSpan(
        text: texto,
        style: Tipo.pestana.copyWith(fontWeight: FontWeight.w600),
      ),
      textDirection: direccion,
      maxLines: 1,
    )..layout();
    if (medida.width > 0) {
      limite = limite < anchoDeColumna / medida.width
          ? limite
          : anchoDeColumna / medida.width;
    }
    medida.dispose();
  }
  return limite < 1 ? 1 : limite;
}
