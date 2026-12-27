import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

/// La caja de una oferta en la grilla: la foto arriba y sus renglones debajo. La comparten la
/// tarjeta y su esqueleto, para que al llegar los datos nada se corra.
class MarcoDePublicacion extends StatelessWidget {
  const MarcoDePublicacion({
    super.key,
    required this.foto,
    required this.textos,
  });

  final Widget foto;
  final List<Widget> textos;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return DecoratedBox(
      decoration: BoxDecoration(
        color: t.surface,
        borderRadius: BorderRadius.circular(Radios.lg),
        border: Border.all(color: t.fieldBorder, width: Borde.fino),
      ),
      child: Padding(
        padding: const EdgeInsets.all(Espacio.s1),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            foto,
            Padding(
              padding: const EdgeInsets.fromLTRB(
                Espacio.s2,
                Espacio.s2,
                Espacio.s2,
                Espacio.s2,
              ),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: textos,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
