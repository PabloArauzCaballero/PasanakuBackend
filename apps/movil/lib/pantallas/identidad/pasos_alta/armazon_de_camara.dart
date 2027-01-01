import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// Lo que va sobre el visor ya encendido: cabecera arriba, pie abajo y la guía en
/// el hueco que queda entre los dos.
///
/// Las dos franjas tienen fondo sólido porque el texto blanco sobre la imagen de la
/// cámara se pierde cuando lo de atrás es claro; y la guía no se mide contra toda la
/// pantalla porque entonces el óvalo queda tapado arriba y abajo. Si una franja no
/// entra (consejos abiertos, letra grande, pantalla chica) se desplaza ella sola.
class ArmazonDeCamara extends StatelessWidget {
  const ArmazonDeCamara({
    super.key,
    required this.cabecera,
    required this.guia,
    required this.pie,
  });

  static const claveCabecera = Key('franja-cabecera-de-camara');
  static const clavePie = Key('franja-pie-de-camara');

  final Widget cabecera;
  final Widget guia;
  final Widget pie;

  @override
  Widget build(BuildContext context) => LayoutBuilder(
    builder: (context, medidas) => Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _franja(claveCabecera, medidas.maxHeight * 0.45, cabecera),
        Expanded(child: guia),
        _franja(clavePie, medidas.maxHeight * 0.4, pie, alFinal: true),
      ],
    ),
  );

  Widget _franja(Key clave, double tope, Widget hijo, {bool alFinal = false}) =>
      ConstrainedBox(
        key: clave,
        constraints: BoxConstraints(maxHeight: tope),
        child: ColoredBox(
          color: Paleta.ink,
          child: SingleChildScrollView(reverse: alFinal, child: hijo),
        ),
      );
}
