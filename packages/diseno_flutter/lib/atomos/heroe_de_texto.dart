import 'package:flutter/material.dart';

/// Un texto que **viaja** de una pantalla a otra en lugar de desaparecer y reaparecer
/// (H5.S2.M3, «hero compartido»: el nombre de la tarjeta del grupo se vuelve el título
/// del detalle).
///
/// Origen y destino usan el mismo [etiqueta] y cada uno su [estilo]; durante el vuelo el
/// estilo se interpola, así el tamaño de la letra cambia de forma continua y no a saltos.
/// Es solo texto: no lleva importes ni nada que se pueda leer mal a mitad de camino.
///
/// - **Reducir movimiento:** la ruta ya no anima, no hay vuelo; el texto aparece en su sitio.
/// - **Lector de pantalla:** no agrega nodos; el texto se lee como cualquier otro.
/// - Dos [HeroeDeTexto] con la misma [etiqueta] en la misma pantalla es un error de
///   Flutter: la etiqueta tiene que identificar al elemento (`grupo-<id>`).
class HeroeDeTexto extends StatelessWidget {
  const HeroeDeTexto({
    super.key,
    required this.etiqueta,
    required this.texto,
    required this.estilo,
    this.maxLineas = 1,
  });

  final Object etiqueta;
  final String texto;
  final TextStyle estilo;
  final int maxLineas;

  Widget _texto(TextStyle estilo) => Material(
    type: MaterialType.transparency,
    child: Text(
      texto,
      style: estilo,
      maxLines: maxLineas,
      overflow: TextOverflow.ellipsis,
    ),
  );

  @override
  Widget build(BuildContext context) => Hero(
    tag: etiqueta,
    flightShuttleBuilder: (contexto, animacion, direccion, desde, hacia) {
      final origen = desde.findAncestorWidgetOfExactType<HeroeDeTexto>();
      final destino = hacia.findAncestorWidgetOfExactType<HeroeDeTexto>();
      final inicio = (origen ?? this).estilo;
      final fin = (destino ?? this).estilo;
      return AnimatedBuilder(
        animation: animacion,
        builder: (_, _) => _texto(
          TextStyle.lerp(
            inicio,
            fin,
            Curves.easeInOut.transform(animacion.value),
          )!,
        ),
      );
    },
    child: _texto(estilo),
  );
}
