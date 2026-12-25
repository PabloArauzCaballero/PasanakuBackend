import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'marco_de_escaneo.dart';
import 'textos_invitacion.dart';

/// La cámara con su marco encima. Un visor cuadrado: el QR es cuadrado y así el marco calza en
/// cualquier ancho, sin estirarse en tableta.
class VisorDeEscaneo extends StatelessWidget {
  const VisorDeEscaneo({
    super.key,
    required this.etiqueta,
    required this.rechazado,
    required this.visor,
  });
  final String etiqueta;
  final bool rechazado;
  final Widget visor;

  @override
  Widget build(BuildContext context) => Center(
    child: ConstrainedBox(
      constraints: const BoxConstraints(maxWidth: 360),
      child: AspectRatio(
        aspectRatio: 1,
        child: ClipRRect(
          borderRadius: BorderRadius.circular(Radios.xl),
          child: Semantics(
            label: etiqueta,
            child: Stack(
              fit: StackFit.expand,
              children: [
                visor,
                ExcludeSemantics(
                  child: MarcoDeEscaneo(
                    pista: TextosInvitacion.escanearPista,
                    rechazado: rechazado,
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    ),
  );
}
