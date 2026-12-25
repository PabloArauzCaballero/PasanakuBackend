import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/cuenta_regresiva.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu12_cobro_por_qr.dart';
import 'textos_de_pago.dart';

/// A quién se le va a pagar y, si el QR lo fija, cuánto. Es lo que la persona tiene que mirar
/// antes de autorizar: el negocio y el importe van juntos y son lo más grande de la pantalla.
class TarjetaDelCobro extends StatelessWidget {
  const TarjetaDelCobro({super.key, required this.cobro, this.alVencer});
  final CobroLeido cobro;
  final VoidCallback? alVencer;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final nombre = cobro.nombreDelNegocio;
    final monto = cobro.monto;
    final nota = Tipo.cuerpoChico.copyWith(color: t.text2);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Tarjeta(
          child: Column(
            children: [
              // Sin importe en el QR falta lugar para escribirlo: el ícono es lo que sobra.
              if (monto != null) ...[
                ExcludeSemantics(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      color: t.brandBg,
                      shape: BoxShape.circle,
                    ),
                    child: SizedBox.square(
                      dimension: Tactil.minimo + Espacio.s2,
                      child: Icon(IconosDeMarca.tienda, color: t.brandTexto),
                    ),
                  ),
                ),
                const SizedBox(height: Espacio.s3),
              ],
              Text(TextosDePago.vasAPagarA, style: nota),
              const SizedBox(height: Espacio.s1),
              Text(
                nombre ?? TextosDePago.sinNombre,
                textAlign: TextAlign.center,
                style: Tipo.titulo2.copyWith(color: t.text),
              ),
              Text(
                [
                  '${TextosDePago.cuentaDelNegocio} ${cobro.cuentaEnmascarada}',
                  ?cobro.concepto,
                ].join(monto == null ? ' · ' : '\n'),
                textAlign: TextAlign.center,
                style: nota,
              ),
              if (monto != null) ...[
                const SizedBox(height: Espacio.s4),
                FittedBox(
                  fit: BoxFit.scaleDown,
                  child: Monto(
                    monto: monto,
                    moneda: cobro.moneda,
                    etiqueta: TextosDePago.importe,
                    estilo: Tipo.cifraSaldo.copyWith(color: t.text),
                  ),
                ),
              ],
              if (cobro.expiraEn case final expira?) ...[
                const SizedBox(height: Espacio.s3),
                CuentaRegresiva(
                  vence: expira,
                  etiqueta: TextosDePago.venceEn,
                  alVencer: alVencer,
                ),
              ],
            ],
          ),
        ),
        if (nombre == null) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: TextosDePago.sinNombreAviso,
            detalle: TextosDePago.sinNombreDetalle(cobro.cuentaEnmascarada),
            tono: Tono.aviso,
          ),
        ],
      ],
    );
  }
}
