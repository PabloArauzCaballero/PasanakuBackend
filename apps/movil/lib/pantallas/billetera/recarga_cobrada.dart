import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_recarga.dart';

/// Lo que el banco cobró y no entró solo al saldo (CU-174). Mientras está en revisión manda
/// sobre cualquier estado de la orden: sin QR, sin pasos para pagar y sin «generar otro», para
/// que nadie pague dos veces. Recargar de nuevo sigue disponible desde la billetera.
class RecargaCobrada extends StatelessWidget {
  const RecargaCobrada({
    super.key,
    required this.cobro,
    required this.comprobante,
    required this.otraRecarga,
  });

  final CobroRecibidoDeRecarga cobro;
  final String comprobante;
  final VoidCallback otraRecarga;

  /// La vista que reemplaza a la orden, o `null` si la orden ya cuenta lo que pasó.
  static Widget? enLugarDe(SalidaRecarga orden, VoidCallback otraRecarga) {
    final cobro = orden.cobroRecibido;
    if (cobro == null) return null;
    // Con la orden acreditada o reversada, lo resuelto ya lo cuenta la pantalla de siempre. Nunca
    // se le dice «no se cobró» a quien ya tiene la plata en su saldo.
    if (cobro.estado != CobroRecibidoDeRecargaEstadoEnum.EN_REVISION &&
        (orden.estado == 'ACREDITADA' || orden.estado == 'REVERSADA')) {
      return null;
    }
    return SingleChildScrollView(
      child: RecargaCobrada(
        cobro: cobro,
        comprobante: orden.ordenRecargaId,
        otraRecarga: otraRecarga,
      ),
    );
  }

  /// Si la plata de esta orden ya está en el saldo, por el camino que sea.
  static bool entroAlSaldo(SalidaRecarga? orden) =>
      orden?.estado == 'ACREDITADA' ||
      orden?.cobroRecibido?.estado ==
          CobroRecibidoDeRecargaEstadoEnum.ACREDITADO;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final (icono, tono, titulo, detalle) = switch (cobro.estado) {
      CobroRecibidoDeRecargaEstadoEnum.EN_REVISION => (
        IconosDeMarca.enEspera,
        Tono.aviso,
        TextosDeRecarga.pagoEnRevision,
        TextosDeRecarga.pagoEnRevisionDetalle,
      ),
      CobroRecibidoDeRecargaEstadoEnum.ACREDITADO => (
        IconosDeMarca.enEspera,
        Tono.info,
        TextosDeRecarga.pagoAcreditado,
        TextosDeRecarga.pagoAcreditadoDetalle,
      ),
      _ => (
        IconosDeMarca.tramiteFallido,
        Tono.error,
        TextosDeRecarga.pagoNoCobrado,
        TextosDeRecarga.pagoNoCobradoDetalle,
      ),
    };
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
            child: EstadoDeTramite(
              icono: icono,
              tono: tono,
              titulo: titulo,
              detalle: detalle,
              extra: FittedBox(
                fit: BoxFit.scaleDown,
                child: Monto(
                  monto: cobro.monto.monto,
                  moneda: cobro.monto.moneda.value,
                  etiqueta: TextosDeRecarga.montoRecibido,
                  estilo: Tipo.cifraGrande.copyWith(color: t.text),
                ),
              ),
            ),
          ),
        ),
        const SizedBox(height: Espacio.s3),
        SelectableText(
          TextosDeRecarga.comprobante(comprobante),
          style: Tipo.cuerpoChico.copyWith(color: t.text2),
          textAlign: TextAlign.center,
        ),
        if (cobro.estado != CobroRecibidoDeRecargaEstadoEnum.EN_REVISION) ...[
          const SizedBox(height: Espacio.s4),
          Boton(
            texto: TextosDeRecarga.hacerOtraRecarga,
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: otraRecarga,
          ),
        ],
      ],
    );
  }
}
