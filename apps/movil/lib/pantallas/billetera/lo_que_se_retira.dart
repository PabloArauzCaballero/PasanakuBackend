import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu11_cotizar_retiro.dart';
import '../../dominio/cu11_cuenta_de_retiro.dart';
import 'textos_de_retiro.dart';

/// Cuánto llega y a qué cuenta, al lado de lo que lo autoriza: el botón y el código (vinculación
/// dinámica: quien paga ve importe y destino en cada paso).
class LoQueSeRetira extends StatelessWidget {
  const LoQueSeRetira({
    super.key,
    required this.cotizada,
    required this.cuenta,
  });
  final CotizacionDeRetiro? cotizada;
  final CuentaDeRetiro? cuenta;

  @override
  Widget build(BuildContext context) {
    final neto = cotizada?.cotizacion.neto;
    final cuenta = this.cuenta;
    if (neto == null || cuenta == null) return const SizedBox.shrink();
    return Text(
      TextosDeRetiro.recibisEn(
        formatearMonto(monto: neto.monto, moneda: neto.moneda.value),
        '${cuenta.entidadFinanciera} ${cuenta.enmascarado}'.trim(),
      ),
      textAlign: TextAlign.center,
      style: Tipo.cuerpoFuerte.copyWith(color: Tokens.of(context).text),
    );
  }
}
