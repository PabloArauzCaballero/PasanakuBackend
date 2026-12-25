import 'package:flutter/widgets.dart';

/// Tope del contrato para el descargo y para la apelación.
const topeDelEscrito = 2000;

/// Corta donde corta el servidor, que cuenta unidades UTF-16 (un emoji son dos o más), sin partir un
/// carácter. Es la misma cuenta que muestra el contador.
TextEditingValue hastaElTope(TextEditingValue _, TextEditingValue nuevo) {
  if (nuevo.text.length <= topeDelEscrito) return nuevo;
  final corto = StringBuffer();
  for (final c in nuevo.text.characters) {
    if (corto.length + c.length > topeDelEscrito) break;
    corto.write(c);
  }
  return TextEditingValue(
    text: corto.toString(),
    selection: TextSelection.collapsed(offset: corto.length),
  );
}
