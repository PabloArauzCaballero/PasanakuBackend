import 'package:aportaya_cliente_aportes/aportaya_cliente_aportes.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/codigo_q_r.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_de_la_cuota_por_qr.dart';

/// La orden vigente: cuánto, el QR, hasta cuándo sirve y su referencia.
class TarjetaDeLaCuotaPorQr extends StatelessWidget {
  const TarjetaDeLaCuotaPorQr({
    super.key,
    required this.orden,
    required this.alVencer,
  });
  final OrdenDeCobroDeCuota orden;
  final VoidCallback alVencer;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.center,
        children: [
          if (orden.esDePrueba) ...[
            const ChipEstado(
              texto: TextosDeLaCuotaPorQr.dePrueba,
              tono: Tono.aviso,
              icono: IconosDeMarca.qr,
            ),
            const SizedBox(height: Espacio.s3),
          ],
          Text(
            TextosDeLaCuotaPorQr.vas,
            style: Tipo.etiqueta.copyWith(color: t.text2),
          ),
          FittedBox(
            fit: BoxFit.scaleDown,
            child: Monto(
              monto: orden.monto.monto,
              moneda: orden.monto.moneda.value,
              etiqueta: TextosDeLaCuotaPorQr.vas,
              estilo: Tipo.cifraSaldo.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s4),
          LayoutBuilder(
            builder: (context, limites) => CodigoQR(
              contenido: orden.contenidoQr!,
              etiqueta: TextosDeLaCuotaPorQr.etiquetaDelQr,
              tamano: (limites.maxWidth - Espacio.s6).clamp(
                Espacio.s7 * 4,
                Espacio.s7 * 4.5,
              ),
            ),
          ),
          const SizedBox(height: Espacio.s3),
          CuentaRegresiva(
            key: ValueKey(orden.ordenCobroId),
            vence: orden.expiraEn,
            etiqueta: TextosDeLaCuotaPorQr.venceEn,
            alVencer: alVencer,
          ),
          const SizedBox(height: Espacio.s2),
          Text(
            '${TextosDeLaCuotaPorQr.referencia}: ${orden.referencia}',
            textAlign: TextAlign.center,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
        ],
      ),
    );
  }
}
