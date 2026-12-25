import 'package:flutter/material.dart';

/// El logo de Aporteo tal como lo diseñó el equipo: los arcos, «APORTEO» y el lema
/// «Juntos aportamos, juntos avanzamos.».
///
/// A diferencia de [Marca], no se dibuja: es la imagen del diseño, sin el verde de
/// fondo (`herramientas/marca-aporteo/generar.py`), para que se apoye sobre el verde
/// de la banda de entrada. Es blanco y naranja: va siempre sobre un fondo verde
/// oscuro (`heroInicio`/`heroFin`), que es igual en claro y en oscuro.
class LogoAporteo extends StatelessWidget {
  const LogoAporteo({super.key, this.ancho = 240});

  /// El ancho en px lógicos; el alto sale de la proporción del diseño.
  final double ancho;

  @override
  Widget build(BuildContext context) => _ImagenDeMarca(
    ruta: 'assets/marca/logo_aporteo.png',
    proporcion: 240 / 204,
    ancho: ancho,
    etiqueta: 'Aporteo. Juntos aportamos, juntos avanzamos.',
  );
}

/// Solo los arcos de Aporteo, sin la palabra: el mismo dibujo del ícono de la app.
/// Blanco y naranja, para fondos verdes oscuros.
class IsotipoAporteo extends StatelessWidget {
  const IsotipoAporteo({super.key, this.ancho = 72});

  final double ancho;

  @override
  Widget build(BuildContext context) => _ImagenDeMarca(
    ruta: 'assets/marca/isotipo_aporteo.png',
    proporcion: 96 / 84,
    ancho: ancho,
    etiqueta: 'Aporteo',
  );
}

class _ImagenDeMarca extends StatelessWidget {
  const _ImagenDeMarca({
    required this.ruta,
    required this.proporcion,
    required this.ancho,
    required this.etiqueta,
  });

  final String ruta;

  /// Ancho sobre alto de la imagen. Reserva el alto desde el primer cuadro: sin esto lo que está
  /// debajo saltaba cuando la imagen terminaba de cargar.
  final double proporcion;
  final double ancho;
  final String etiqueta;

  @override
  Widget build(BuildContext context) => Semantics(
    label: etiqueta,
    image: true,
    child: Image(
      image: AssetImage(ruta, package: 'aportaya_diseno'),
      width: ancho,
      height: ancho / proporcion,
      fit: BoxFit.contain,
      excludeFromSemantics: true,
      // Si el recurso faltara, la banda no se rompe: queda el espacio, sin texto crudo.
      errorBuilder: (_, _, _) =>
          SizedBox(width: ancho, height: ancho / proporcion),
    ),
  );
}
