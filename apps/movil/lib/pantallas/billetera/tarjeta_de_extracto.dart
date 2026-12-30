import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos.dart';
import 'textos_del_extracto.dart';

/// El extracto generado como un comprobante: el período arriba, el saldo al cierre como cifra
/// protagonista y la cantidad de movimientos debajo. Solo lo que el servidor devuelve.
class TarjetaDeExtracto extends StatelessWidget {
  const TarjetaDeExtracto({
    super.key,
    required this.desde,
    required this.hasta,
    required this.saldoFinal,
    required this.moneda,
    this.cantidadMovimientos,
    this.diasSinCerrar = false,
  });
  final DateTime desde;
  final DateTime hasta;
  final String saldoFinal;
  final String moneda;
  final int? cantidadMovimientos;

  /// Hay días del período sin cierre de Contabilidad: el PDF lo dice y la pantalla también.
  final bool diasSinCerrar;

  /// «1 sep 2026 – 30 sep 2026».
  static String textoDelPeriodo(DateTime desde, DateTime hasta) =>
      '${_dia(desde)} – ${_dia(hasta)}';

  static String _dia(DateTime d) => Fecha.formatearDia(d.toLocal());

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final periodo = textoDelPeriodo(desde, hasta);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          MergeSemantics(
            child: Row(
              children: [
                const IconoEnDisco(icono: IconosDeMarca.periodo),
                const SizedBox(width: Espacio.s3),
                Expanded(
                  child: Text(
                    '${TextosBilletera.periodo}: $periodo',
                    style: Tipo.cuerpo.copyWith(color: t.text),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(height: Espacio.s4),
          Text(
            TextosBilletera.saldoFinalDelPeriodo,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s1),
          FittedBox(
            fit: BoxFit.scaleDown,
            alignment: Alignment.centerLeft,
            child: Monto(
              monto: saldoFinal,
              moneda: moneda,
              etiqueta: TextosBilletera.saldoFinalDelPeriodo,
              estilo: Tipo.cifraGrande.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosDelExtracto.incluyeRetenido,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          if (diasSinCerrar) ...[
            const SizedBox(height: Espacio.s2),
            Text(
              TextosDelExtracto.diasSinCerrar,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          ],
          if (cantidadMovimientos != null) ...[
            const SizedBox(height: Espacio.s4),
            Divider(height: 1, color: t.border),
            const SizedBox(height: Espacio.s3),
            MergeSemantics(
              child: Row(
                children: [
                  const Expanded(
                    child: DatoConIcono(
                      icono: IconosDeMarca.movimientos,
                      texto: TextosBilletera.movimientosDelPeriodo,
                    ),
                  ),
                  Text(
                    '$cantidadMovimientos',
                    style: Tipo.cifra.copyWith(color: t.text),
                  ),
                ],
              ),
            ),
          ],
        ],
      ),
    );
  }
}
