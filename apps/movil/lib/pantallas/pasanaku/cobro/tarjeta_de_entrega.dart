import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/barra_de_pasos.dart';
import 'package:aportaya_diseno/moleculas/desglose_de_cobro.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/mi_cobro.dart';
import 'mi_turno_llego_compartible.dart';
import 'textos_del_cobro.dart';

/// `0`, `0.0`, `0.00`: el neto es cero. Comparación de TEXTO, sin pasar por double (91.1.1).
bool esCero(String monto) => RegExp(r'^0+(\.0+)?$').hasMatch(monto.trim());

/// La entrega del turno: en qué paso va y, línea por línea, de dónde sale lo que te llega
/// (regla 91.3.4). El bruto, cada descuento y el neto son los del servidor: no se recalculan.
class TarjetaDeEntrega extends StatelessWidget {
  const TarjetaDeEntrega({
    super.key,
    required this.entrega,
    this.nombreDelGrupo,
    this.turno,
    this.enProceso = false,
    this.atrasada = false,
  });
  final MiEntrega entrega;

  /// Para la tarjeta «Mi turno llegó», que los nombra.
  final String? nombreDelGrupo;
  final int? turno;

  /// El aviso lo pinta la vista; acá se deja de decir «Programada» y no se muestra otro motivo.
  final bool enProceso;
  final bool atrasada;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final e = entrega;
    final desvio = enProceso && e.desvio == DesvioDeEntrega.enRevision
        ? null
        : e.desvio;
    final rechazado = e.envioRechazado && e.etapa != EtapaDeEntrega.entregada;
    final sinPasos =
        rechazado || (enProceso && e.etapa == EtapaDeEntrega.programada);
    final paso = e.etapa.index;
    final fecha = e.fechaProgramada;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        // H7.S2.M3: solo con la entrega ya ACREDITADA y con algo que recibir (neto > 0).
        // Antes de estar cobrada no se celebra nada (regla 91.3); con neto cero tampoco.
        if (e.etapa == EtapaDeEntrega.entregada && !esCero(e.neto.monto)) ...[
          MiTurnoLlegoCompartible(
            monto: e.neto.monto,
            moneda: e.moneda,
            grupo: nombreDelGrupo,
            turno: turno,
          ),
          const SizedBox(height: Espacio.s3),
        ],
        Tarjeta(
          etiqueta: TextosDelCobro.tuEntrega,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              ChipEstado(
                texto: rechazado
                    ? TextosDelCobro.envioRechazado
                    : desvio != null
                    ? TextosDelCobro.desvioTitulo(desvio)
                    : (sinPasos
                          ? TextosDelCobro.enProceso
                          : TextosDelCobro.pasos[paso]),
                tono: rechazado || desvio != null
                    ? Tono.aviso
                    : (e.etapa == EtapaDeEntrega.entregada
                          ? Tono.ok
                          : Tono.info),
              ),
              if (!sinPasos) ...[
                const SizedBox(height: Espacio.s3),
                BarraDePasos(
                  total: TextosDelCobro.pasos.length,
                  actual: paso + 1,
                  nombre: TextosDelCobro.pasos[paso],
                ),
              ],
              if (fecha != null) ...[
                const SizedBox(height: Espacio.s2),
                Text(
                  // Fecha de calendario sin hora: `formatear` la correría un día (zona).
                  atrasada
                      ? TextosDelCobro.estabaPrevista(Fecha.formatearDia(fecha))
                      : TextosDelCobro.programadaPara(
                          Fecha.formatearDia(fecha),
                        ),
                  style: Tipo.cuerpoChico.copyWith(color: t.text2),
                ),
              ],
            ],
          ),
        ),
        if (rechazado) ...[
          const SizedBox(height: Espacio.s3),
          const Alerta(
            titulo: TextosDelCobro.envioRechazado,
            detalle: TextosDelCobro.envioRechazadoDetalle,
            tono: Tono.aviso,
          ),
        ],
        if (desvio != null) ...[
          const SizedBox(height: Espacio.s3),
          Alerta(
            titulo: TextosDelCobro.desvioTitulo(desvio),
            detalle: TextosDelCobro.desvioDetalle(desvio),
            tono: Tono.aviso,
          ),
        ],
        const SizedBox(height: Espacio.s3),
        DesgloseDeCobro(
          // Una sola moneda: el mapeo ya rechazó un desglose mezclado (R3-26).
          moneda: e.moneda,
          neto: e.neto.monto,
          lineas: [
            (concepto: TextosDelCobro.pozo, monto: e.bruto.monto),
            for (final d in e.deducciones)
              (concepto: d.descripcion, monto: '-${d.monto.monto}'),
          ],
          nota: e.deducciones.isEmpty
              ? TextosDelCobro.sinDescuentos
              : (esCero(e.neto.monto) ? TextosDelCobro.netoCero : null),
        ),
      ],
    );
  }
}
