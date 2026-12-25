import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/desglose_de_cobro.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu10_cotizar_recarga.dart';
import 'textos_de_recarga.dart';

/// El desglose que fija `tarifas` (CU-30): la app solo lo muestra, no lo calcula. Y, antes de
/// cargar, si de esa billetera hoy no puede salir dinero: lo dice el servidor, sin la causa.
class DesgloseDeRecarga extends StatelessWidget {
  const DesgloseDeRecarga({super.key, required this.cotizada});
  final CotizacionDeRecarga cotizada;

  @override
  Widget build(BuildContext context) {
    final c = cotizada.cotizacion;
    final desglose = DesgloseDeCobro(
      moneda: c.neto.moneda.value,
      neto: c.neto.monto,
      lineas: [
        (concepto: TextosDeRecarga.aPagar, monto: c.base_.monto),
        if (!c.gratuita) ...[
          (concepto: TextosDeRecarga.comision, monto: '-${c.comision.monto}'),
          (concepto: TextosDeRecarga.impuesto, monto: '-${c.impuesto.monto}'),
        ],
      ],
      nota: c.gratuita ? TextosDeRecarga.sinCosto : null,
    );
    if (c.salidasDisponibles != false) return desglose;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        desglose,
        const SizedBox(height: Espacio.s4),
        const Alerta(
          tono: Tono.aviso,
          titulo: TextosDeRecarga.sinSalidas,
          detalle: TextosDeRecarga.sinSalidasDetalle,
        ),
      ],
    );
  }
}
