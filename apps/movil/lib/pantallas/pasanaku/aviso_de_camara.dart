import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:flutter/material.dart';

import '../../dominio/puertos/visor_qr.dart';
import 'textos_invitacion.dart';

/// Por qué el escáner no puede usar la cámara, con la salida que corresponde a cada caso.
class AvisoDeCamara extends StatelessWidget {
  const AvisoDeCamara({
    super.key,
    required this.problema,
    required this.alAbrirAjustes,
  });
  final ProblemaDeCamara problema;
  final VoidCallback alAbrirAjustes;

  @override
  Widget build(BuildContext context) => Alerta(
    titulo: TextosInvitacion.camaraDenegadaTitulo,
    detalle: switch (problema) {
      ProblemaDeCamara.denegado => TextosInvitacion.camaraDenegadaDetalle,
      ProblemaDeCamara.noDisponible =>
        TextosInvitacion.camaraNoDisponibleDetalle,
      ProblemaDeCamara.otro => TextosInvitacion.camaraOtroDetalle,
    },
    tono: Tono.aviso,
    accion: problema == ProblemaDeCamara.denegado
        ? TextButton(
            onPressed: alAbrirAjustes,
            child: const Text(TextosInvitacion.abrirAjustes),
          )
        : null,
  );
}
