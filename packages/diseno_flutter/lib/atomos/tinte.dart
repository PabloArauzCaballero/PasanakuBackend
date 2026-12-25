import 'package:flutter/material.dart';

import '../tokens/tokens.dart';

/// Un tono suave para **distinguir** una cosa de otra (una categoría, un negocio, un tipo de
/// fila), sacado de los tokens que ya existen. No es un estado: por eso no hay verde de «bien»
/// ni rojo de «mal», y nunca es lo único que diferencia; siempre va con un ícono o un texto.
enum Tinte { marca, cielo, uva, miel }

extension TinteColores on Tinte {
  /// Los pares ya se miden a 4,5:1 en los dos temas (`roles-contraste.test.mjs`).
  (Color fondo, Color tinta) coloresDe(Tokens t) => switch (this) {
    Tinte.marca => (t.brandBg, t.brandTexto),
    Tinte.cielo => (t.infoBg, t.infoTexto),
    Tinte.uva => (t.piiBg, t.piiTexto),
    Tinte.miel => (t.warnBg, t.avisoTexto),
  };
}

/// El tinte de algo que no tiene uno asignado, a partir de una clave estable (el id de un
/// negocio): el mismo hoy, mañana y en otro teléfono. No usa `hashCode`, que puede cambiar.
Tinte tinteDe(String clave) {
  var suma = 0;
  for (final u in clave.codeUnits) {
    suma = (suma * 31 + u) % 1000003;
  }
  return Tinte.values[suma % Tinte.values.length];
}
