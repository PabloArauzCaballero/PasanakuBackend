import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:flutter/material.dart';

import 'textos_de_pago.dart';

/// El QR venció antes de pagarlo: se pide otro.
class CobroVencido extends StatelessWidget {
  const CobroVencido({super.key, required this.alEscanearOtro});
  final VoidCallback alEscanearOtro;

  @override
  Widget build(BuildContext context) => EstadoVacio(
    titulo: TextosDePago.vencido,
    mensaje: TextosDePago.vencidoDetalle,
    accion: Boton(
      texto: TextosDePago.escanearOtro,
      variante: BotonVariante.primario,
      onPressed: alEscanearOtro,
    ),
  );
}
