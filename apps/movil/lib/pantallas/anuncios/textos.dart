/// Voz de marca de los anuncios dentro de la app.
library;

class TextosDeAnuncios {
  static const marca = 'Publicidad';
  static String de(String anunciante) => 'De $anunciante';
  static const verTienda = 'Ver en la tienda';

  /// Lo que dice el lector: primero que es publicidad, después de quién es y qué dice.
  static String etiqueta(String anunciante, String titulo, String? texto) => [
    '$marca de $anunciante',
    titulo,
    if (texto != null && texto.isNotEmpty) texto,
  ].join('. ');
}
