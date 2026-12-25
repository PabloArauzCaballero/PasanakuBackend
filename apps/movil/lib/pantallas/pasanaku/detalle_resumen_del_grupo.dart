import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/icono_en_disco.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/progreso.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_detalle_del_grupo.dart';

/// La tarjeta de arriba del grupo: estado, aporte, cupos y lo que el contrato ya
/// permite decir del pozo (UX-M-04). El pozo por periodo es el aporte por la cantidad
/// de cupos, calculado en centavos enteros (`multiplicarMonto`), nunca con `double`.
/// Las fechas no llegan en `DetalleDelGrupo`: se dice que faltan, no se inventan.
class DetalleResumenDelGrupo extends StatelessWidget {
  const DetalleResumenDelGrupo({super.key, required this.detalle});
  final DetalleDelGrupo detalle;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final d = detalle;
    final monto = formatearMonto(monto: d.montoAporte, moneda: d.moneda);
    final pozo = d.cuposTotales > 0
        ? formatearMonto(
            monto: multiplicarMonto(
              monto: d.montoAporte,
              veces: d.cuposTotales,
            ),
            moneda: d.moneda,
          )
        : null;
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          ChipEstado(
            texto: TextosDetalleDelGrupo.estado(d.estado),
            tono: d.estado == 'CONFORMADO' ? Tono.ok : Tono.info,
          ),
          const SizedBox(height: Espacio.s3),
          Row(
            children: [
              const IconoEnDisco(icono: IconosDeMarca.periodo),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Text(
                  TextosDetalleDelGrupo.aporte(monto, d.periodicidad),
                  style: Tipo.titulo3.copyWith(color: t.text),
                ),
              ),
            ],
          ),
          if (pozo != null) ...[
            const SizedBox(height: Espacio.s3),
            DatoConIcono(
              icono: IconosDeMarca.ahorro,
              texto: TextosDetalleDelGrupo.pozo(pozo, d.cuposTotales),
              fuerte: true,
            ),
          ],
          const SizedBox(height: Espacio.s3),
          Progreso(
            valor: d.cuposTotales == 0 ? 0 : d.cuposOcupados / d.cuposTotales,
            etiqueta: TextosDetalleDelGrupo.cupos(
              d.cuposOcupados,
              d.cuposTotales,
            ),
          ),
          const SizedBox(height: Espacio.s2),
          DatoConIcono(
            icono: IconosDeMarca.grupos,
            texto: TextosDetalleDelGrupo.cupos(d.cuposOcupados, d.cuposTotales),
          ),
          const SizedBox(height: Espacio.s2),
          const DatoConIcono(
            icono: IconosDeMarca.fecha,
            texto: TextosDetalleDelGrupo.fechasPendientes,
          ),
        ],
      ),
    );
  }
}
