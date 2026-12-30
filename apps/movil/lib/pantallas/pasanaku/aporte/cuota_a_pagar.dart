import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../tarjeta_del_monto_del_periodo.dart';
import 'dominio/motivos_del_aporte.dart';
import 'dominio/obligacion_abierta.dart';
import 'dominio/saldo_para_la_cuota.dart';
import 'saldo_de_la_cuota.dart';
import 'textos_del_aporte.dart';

/// La cuota leída del servidor en sus cuatro estados (cargando, con datos, sin lectura y
/// falla). Una falla de regla (404 o 4xx) se explica SIN «Volver a intentar» (R3-12); una
/// respuesta fuera de contrato o de red sí se reintenta (R3-02).
class LecturaDeLaCuota extends StatelessWidget {
  const LecturaDeLaCuota({
    super.key,
    required this.cuota,
    required this.saldo,
    required this.reintentar,
  });
  final AsyncValue<ObligacionAbierta> cuota;
  final SaldoParaLaCuota saldo;
  final VoidCallback reintentar;

  @override
  Widget build(BuildContext context) {
    final error = cuota.error;
    if (cuota.hasError &&
        (error is LecturaDeCuotaNoDisponible ||
            error is CuotaNoEncontrada ||
            esRechazoDeRegla(error))) {
      return Alerta(
        titulo: (error as ErrorPresentable).mensaje,
        tono: error is LecturaDeCuotaNoDisponible ? Tono.info : Tono.aviso,
      );
    }
    return EstadoDePantalla<ObligacionAbierta>(
      valor: cuota,
      etiquetaDeCarga: TextosDelAporte.buscando,
      mensajeVacio: '',
      reintentar: reintentar,
      exito: (o) => _Cuota(o, saldo),
    );
  }
}

class _Cuota extends StatelessWidget {
  const _Cuota(this.o, this.saldo);
  final ObligacionAbierta o;
  final SaldoParaLaCuota saldo;

  @override
  Widget build(BuildContext context) {
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        TarjetaDelMontoDelPeriodo(
          monto: o.pendiente.monto,
          moneda: o.pendiente.moneda,
          etiqueta: TextosDelAporte.teFaltaPagar,
          nota: null,
        ),
        const SizedBox(height: Espacio.s2),
        // Fecha de calendario: `formatearDia`, sin corrimiento de zona.
        Text(
          o.vencida
              ? TextosDelAporte.vencio(Fecha.formatearDia(o.vence))
              : TextosDelAporte.vence(Fecha.formatearDia(o.vence)),
          style: Tipo.cuerpo.copyWith(color: Tokens.of(context).text),
        ),
        if (o.devolucionEnCamino case final d?) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: TextosDelAporte.devolucionEnCamino(
              formatearMonto(monto: d.monto, moneda: d.moneda),
            ),
            detalle: TextosDelAporte.devolucionEnCaminoDetalle,
            tono: Tono.info,
          ),
        ],
        if (o.pagoEnProceso) ...[
          const SizedBox(height: Espacio.s3),
          const Alerta(
            titulo: TextosDelAporte.enProceso,
            detalle: TextosDelAporte.enProcesoDetalle,
            tono: Tono.info,
          ),
        ] else if (!o.pagada && o.admitePago) ...[
          const SizedBox(height: Espacio.s3),
          SaldoDeLaCuota(estado: saldo),
        ],
      ],
    );
  }
}
