import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/lo_que_me_corresponde.dart';
import 'textos_del_reparto.dart';

/// Una cosa que la persona recibe: de qué grupo, cuánto, por qué y en qué está.
class TarjetaDeCorresponde extends StatelessWidget {
  const TarjetaDeCorresponde({super.key, required this.corresponde});
  final Corresponde corresponde;

  Tono get _tono => switch (corresponde.enQueEsta) {
    EnQueEsta.pagado => Tono.ok,
    EnQueEsta.sinDevolucion => Tono.neutro,
    EnQueEsta.esperaBilletera || EnQueEsta.esperaPlata => Tono.aviso,
    EnQueEsta.enCamino || EnQueEsta.esperaAlCierre => Tono.info,
  };

  /// Pagado es un instante; la fecha prevista del cierre, un día de calendario.
  String? get _fecha {
    final f = corresponde.fecha;
    if (f == null) return null;
    return corresponde.enQueEsta == EnQueEsta.pagado
        ? Fecha.formatear(f.toIso8601String())
        : Fecha.formatearDia(f);
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = corresponde;
    final i = c.importe;
    final importe = i == null
        ? null
        : formatearMonto(monto: i.monto, moneda: i.moneda);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            c.grupo ?? TextosDelReparto.grupoSinNombre,
            style: Tipo.cuerpoFuerte.copyWith(color: t.text),
          ),
          Text(
            TextosDelReparto.porQue(c.porQue),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          if (importe != null && c.enQueEsta != EnQueEsta.sinDevolucion) ...[
            const SizedBox(height: Espacio.s2),
            Text(
              c.enQueEsta == EnQueEsta.esperaAlCierre
                  ? TextosDelReparto.hasta(importe)
                  : importe,
              style: Tipo.cifra.copyWith(color: t.text),
            ),
          ],
          const SizedBox(height: Espacio.s2),
          ChipEstado(texto: TextosDelReparto.estado(c.enQueEsta), tono: _tono),
          const SizedBox(height: Espacio.s2),
          Text(
            TextosDelReparto.detalle(c.enQueEsta, fecha: _fecha),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
        ],
      ),
    );
  }
}
