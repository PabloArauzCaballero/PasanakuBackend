import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../dominio/cu12_cobro_por_qr.dart';
import '../../dominio/cu12_pagar_qr.dart';
import 'fallo_del_pago.dart';
import 'notas_del_pago.dart';
import 'textos_de_pago.dart';

/// Lo que va junto al botón que paga: qué pasó con el último intento, o qué va a pasar; a quién
/// se le paga; y el botón con el importe escrito.
class PieDelPago extends StatelessWidget {
  const PieDelPago({
    super.key,
    required this.cobro,
    required this.monto,
    required this.pago,
    this.buscando = false,
    required this.motivoDeBloqueo,
    required this.alPagar,
  });

  final CobroLeido cobro;
  final String? monto;
  final AsyncValue<ComprobanteDePago?> pago;

  /// Se está mirando si ya salió un pago igual.
  final bool buscando;
  final String? motivoDeBloqueo;
  final VoidCallback? alPagar;

  @override
  Widget build(BuildContext context) {
    final enDuda = pago.hasError && pagoEnDuda(pago.error!);
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: Espacio.s3),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          if (pago.hasError) ...[
            FalloDelPago(error: pago.error!, enDuda: enDuda),
            const SizedBox(height: Espacio.s3),
          ] else if (cobro.monto != null) ...[
            const SePagaAlInstante(),
            const SizedBox(height: Espacio.s2),
          ],
          // Con el teclado en pantalla la tarjeta del negocio se va para arriba: a quién se le
          // paga queda SIEMPRE junto al botón que autoriza.
          if (cobro.monto == null) ...[
            AQuienLePagas(cobro: cobro),
            const SizedBox(height: Espacio.s2),
          ],
          Boton(
            key: const ValueKey('pagar-qr'),
            texto: enDuda
                ? TextosDePago.comprobar
                : monto == null
                ? TextosDePago.pagar
                : TextosDePago.pagarImporte(
                    formatearMonto(monto: monto!, moneda: cobro.moneda),
                  ),
            icono: enDuda ? IconosDeMarca.reintentar : null,
            variante: BotonVariante.primario,
            expandido: true,
            cargando: pago.isLoading || buscando,
            motivoDeBloqueo: motivoDeBloqueo,
            onPressed: alPagar,
          ),
        ],
      ),
    );
  }
}
