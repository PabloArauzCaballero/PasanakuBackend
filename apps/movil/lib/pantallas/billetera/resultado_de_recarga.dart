import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_recarga.dart';

/// Por qué esta orden de recarga ya no se puede pagar.
enum CierreDeRecarga { vencida, rechazada, reversada }

/// El cierre sin acreditar: dice qué pasó, qué NO hacer (no pagar de nuevo) y ofrece la salida
/// única, «Generar otro QR». No lleva QR ni «Simular pago»: no hay nada que pagar acá.
class RecargaSinAcreditar extends StatelessWidget {
  const RecargaSinAcreditar({
    super.key,
    required this.cierre,
    required this.generarOtro,
    this.sinQr = false,
  });

  /// La orden nunca tuvo QR: no se habla de uno.
  final bool sinQr;
  final CierreDeRecarga cierre;
  final VoidCallback generarOtro;

  @override
  Widget build(BuildContext context) {
    final vencida = cierre == CierreDeRecarga.vencida;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          child: Padding(
            padding: const EdgeInsets.symmetric(vertical: Espacio.s4),
            child: EstadoDeTramite(
              icono: vencida
                  ? IconosDeMarca.enEspera
                  : IconosDeMarca.tramiteFallido,
              tono: vencida ? Tono.aviso : Tono.error,
              titulo: switch (cierre) {
                CierreDeRecarga.vencida =>
                  sinQr
                      ? TextosDeRecarga.recargaVencida
                      : TextosDeRecarga.qrVencido,
                CierreDeRecarga.rechazada => TextosDeRecarga.recargaRechazada,
                CierreDeRecarga.reversada => TextosDeRecarga.recargaReversada,
              },
              detalle: switch (cierre) {
                CierreDeRecarga.vencida =>
                  sinQr
                      ? TextosDeRecarga.recargaVencidaDetalle
                      : TextosDeRecarga.qrVencidoDetalle,
                CierreDeRecarga.rechazada =>
                  TextosDeRecarga.recargaRechazadaDetalle,
                CierreDeRecarga.reversada =>
                  TextosDeRecarga.recargaReversadaDetalle,
              },
            ),
          ),
        ),
        const SizedBox(height: Espacio.s4),
        Boton(
          texto: sinQr
              ? TextosDeRecarga.hacerOtraRecarga
              : TextosDeRecarga.generarOtroQr,
          variante: BotonVariante.primario,
          expandido: true,
          onPressed: generarOtro,
        ),
      ],
    );
  }
}
