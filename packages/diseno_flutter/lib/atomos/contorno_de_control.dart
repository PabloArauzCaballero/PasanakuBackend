import 'package:flutter/widgets.dart';

import '../tokens/tokens.dart';

/// El contorno de un control **vacío** (campo, casilla, radio, dígito de un código): lo único
/// que dice dónde se toca o se escribe, así que llega a 3:1 contra su fondo (WCAG 1.4.11).
///
/// `fieldBorder` no llega (1,52:1 en claro, 1,69:1 en oscuro) y su valor lo fija la bóveda;
/// `text3` ya existe y pasa en los dos temas. `fieldBorder` queda para lo que se reconoce por
/// su texto (un botón, una tecla, una tarjeta).
extension ContornoDeControl on Tokens {
  Color get contornoDeControl => text3;
}
