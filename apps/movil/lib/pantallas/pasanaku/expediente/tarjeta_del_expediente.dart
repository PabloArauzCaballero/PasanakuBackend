import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/monto.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/dinero/formatear.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'dominio/mi_expediente.dart';
import 'textos_del_expediente.dart';

Tono tonoDelCaso(SituacionDelCaso s) => switch (s) {
  SituacionDelCaso.puedeResponder || SituacionDelCaso.puedeApelar => Tono.aviso,
  SituacionDelCaso.cerrado => Tono.ok,
  _ => Tono.info,
};

/// «La Paz» va con espacio duro: no se parte entre renglones.
String fechaDelCaso(DateTime d) => Fecha.formatear(
  d.toUtc().toIso8601String(),
).replaceFirst('(La Paz)', '(La\u00a0Paz)');

/// Un caso en la lista: por qué, cuánto, en qué está y hasta cuándo se puede responder.
class TarjetaDelExpediente extends StatelessWidget {
  const TarjetaDelExpediente({
    super.key,
    required this.expediente,
    required this.alTocar,
  });
  final MiExpediente expediente;
  final VoidCallback alTocar;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final e = expediente;
    final motivo = TextosDelExpediente.motivo(e.tipo);
    final estado = TextosDelExpediente.estado(e.situacion);
    final limite = e.limite;
    final plazo = limite == null
        ? null
        : TextosDelExpediente.respondeHasta(fechaDelCaso(limite));
    return Tarjeta(
      key: ValueKey('expediente-${e.id}'),
      onTap: alTocar,
      etiqueta: [
        motivo,
        formatearMonto(monto: e.monto, moneda: e.moneda),
        estado,
        ?plazo,
      ].join('. '),
      child: ExcludeSemantics(
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            ChipEstado(texto: estado, tono: tonoDelCaso(e.situacion)),
            const SizedBox(height: Espacio.s2),
            Text(motivo, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
            Monto(
              monto: e.monto,
              moneda: e.moneda,
              estilo: Tipo.cuerpo.copyWith(color: t.text),
            ),
            if (plazo != null) ...[
              const SizedBox(height: Espacio.s1),
              Text(plazo, style: Tipo.cuerpoFuerte.copyWith(color: t.text)),
            ],
          ],
        ),
      ),
    );
  }
}
