import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/moleculas/desglose_de_cobro.dart';
import 'package:flutter/widgets.dart';

/// El desglose que fija `tarifas` (CU-30) para cargar o retirar: la app lo muestra, no lo
/// calcula.
class DesgloseDeCotizacion extends StatelessWidget {
  const DesgloseDeCotizacion({
    super.key,
    required this.cotizacion,
    required this.base,
    required this.comision,
    required this.impuesto,
    required this.sinCosto,
  });
  final SalidaCotizacionOperacion cotizacion;
  final String base;
  final String comision;
  final String impuesto;
  final String sinCosto;

  @override
  Widget build(BuildContext context) {
    final c = cotizacion;
    return DesgloseDeCobro(
      moneda: c.neto.moneda.value,
      neto: c.neto.monto,
      lineas: [
        (concepto: base, monto: c.base_.monto),
        if (!c.gratuita) ...[
          (concepto: comision, monto: '-${c.comision.monto}'),
          (concepto: impuesto, monto: '-${c.impuesto.monto}'),
        ],
      ],
      nota: c.gratuita ? sinCosto : null,
    );
  }
}
