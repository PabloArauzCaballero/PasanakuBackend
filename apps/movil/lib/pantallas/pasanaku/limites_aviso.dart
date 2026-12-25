import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../navegacion/acceso_a_rutas.dart';
import 'textos_invitacion.dart';

/// Por qué un botón de «Grupos» está apagado. Con tope 0 la cuenta todavía no puede
/// (UX-M-12): se ofrece revisar la verificación de identidad, que es lo único que la
/// persona puede hacer desde acá; la causa exacta la decide el servidor y no la manda.
class AvisoDeLimite extends StatelessWidget {
  const AvisoDeLimite({
    super.key,
    required this.texto,
    this.conVerificacion = false,
  });
  final String texto;

  /// Ofrece «Revisar mi verificación»; una sola vez aunque los dos topes sean 0.
  final bool conVerificacion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(texto, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
        if (conVerificacion)
          Align(
            alignment: Alignment.centerLeft,
            child: Boton(
              texto: TextosInvitacion.revisarMiVerificacion,
              variante: BotonVariante.fantasma,
              onPressed: () => context.push(rutaDeVerificarIdentidad),
            ),
          ),
      ],
    );
  }
}
