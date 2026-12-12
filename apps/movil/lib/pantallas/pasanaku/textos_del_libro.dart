/// Textos del libro del grupo (H6.S2.M6), voseo rioplatense como el resto de la app.
abstract final class TextosDelLibro {
  static const cargando = 'Leyendo el libro del grupo';
  static const pozo = 'Pozo del grupo';
  static const pozoOrigen =
      'Lo que dice el libro mayor del grupo, sin ajustes de la app.';
  static const movimientos = 'Movimientos del grupo';
  static const vacio =
      'Todavía no hay movimientos en el libro. Cuando alguien aporte, el movimiento aparece acá '
      'con su fecha.';

  static String fecha(DateTime f) {
    final l = f.toLocal();
    String dos(int n) => n.toString().padLeft(2, '0');
    return '${dos(l.day)}/${dos(l.month)}/${l.year}';
  }
}
