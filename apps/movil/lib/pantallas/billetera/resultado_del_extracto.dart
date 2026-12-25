import 'package:aportaya_cliente_nucleofinanciero/aportaya_cliente_nucleofinanciero.dart'
    show SalidaExtracto;
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../dominio/cu15_emitir_extracto.dart';
import 'boton_de_certificado.dart';
import 'descarga_del_extracto.dart';
import 'lista_del_extracto.dart';
import 'tarjeta_de_extracto.dart';

/// El extracto que se pudo emitir: el saldo, la descarga y cada movimiento.
class ResultadoDelExtracto extends StatelessWidget {
  const ResultadoDelExtracto({
    super.key,
    required this.cuentaId,
    required this.rango,
    required this.extracto,
  });
  final DateTimeRange rango;
  final String cuentaId;
  final SalidaExtracto extracto;

  @override
  Widget build(BuildContext context) {
    final e = extracto;
    return SizedBox(
      width: double.infinity,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          TarjetaDeExtracto(
            desde: e.desde,
            hasta: e.hasta,
            saldoFinal: e.saldoFinal.monto,
            moneda: e.saldoFinal.moneda.value,
            cantidadMovimientos: e.cantidadMovimientos,
            diasSinCerrar: e.diasSinCerrar ?? false,
          ),
          const SizedBox(height: Espacio.s3),
          DescargaDelExtracto(
            parametros: ParametrosExtracto(
              cuentaId: cuentaId,
              desde: rango.start,
              hasta: rango.end,
            ),
          ),
          const SizedBox(height: Espacio.s5),
          BotonDeCertificado(
            periodo: TarjetaDeExtracto.textoDelPeriodo(e.desde, e.hasta),
            moneda: e.saldoFinal.moneda.value,
            saldo: e.saldoFinal.monto,
          ),
          const SizedBox(height: Espacio.s5),
          ListaDelExtracto(cuentaId: cuentaId, desde: e.desde, hasta: e.hasta),
          const SizedBox(height: Espacio.s5),
        ],
      ),
    );
  }
}
