import 'package:flutter/material.dart';

import '../atomos/iconos_de_marca.dart';
import '../atomos/monto.dart';
import '../dinero/formatear.dart' show prefijoDe;
import '../tokens/tokens.dart';

/// **«Mi turno llegó»** (H7.S2.M3, `marketing-ideas` #106): la tarjeta que celebra que la
/// persona **recibió** su entrega. Se muestra solo cuando la entrega ya está acreditada: nada
/// se celebra antes de estar cobrado (regla 91.3). Quien la monta decide eso; esta pieza solo
/// pinta lo que recibe.
///
/// - Dice «Recibiste tu entrega», no «ganaste» ni «premio»: es plata propia que llega, no
///   un sorteo de azar (`voz.md` #4).
/// - El importe es el **neto** que manda el servidor, como cadena del contrato, dibujado con
///   [Monto]; acá no se calcula nada.
/// - Es una tarjeta con dinero de una persona: **no se comparte sola**. Quien la monta
///   ofrece compartirla solo si la persona lo pide, y puede ocultar el importe con
///   [ocultarImporte] (lo que se manda a un chat grupal no tiene por qué llevar la cifra).
class TarjetaMiTurnoLlego extends StatelessWidget {
  const TarjetaMiTurnoLlego({
    super.key,
    required this.monto,
    required this.moneda,
    this.grupo,
    this.turno,
    this.ocultarImporte = false,
    this.titulo = 'Recibiste tu entrega',
  });

  final String monto;
  final String moneda;
  final String? grupo;

  /// El número de turno, si se conoce (1 en adelante). Un valor menor a 1 no se muestra.
  final int? turno;
  final bool ocultarImporte;
  final String titulo;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final conGrupo = grupo != null && grupo!.trim().isNotEmpty;
    final conTurno = turno != null && turno! >= 1;
    final detalle = [
      if (conGrupo) grupo!.trim(),
      if (conTurno) 'turno $turno',
    ].join(' · ');
    return Semantics(
      container: true,
      label: [
        titulo,
        if (detalle.isNotEmpty) detalle,
        if (ocultarImporte) 'importe oculto',
      ].join('. '),
      child: DecoratedBox(
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(Radios.xxl),
          gradient: LinearGradient(
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
            colors: [t.heroInicio, t.heroFin],
          ),
          boxShadow: Elevacion.heroe(t),
        ),
        child: DecoratedBox(
          decoration: BoxDecoration(
            borderRadius: BorderRadius.circular(Radios.xxl),
            gradient: RadialGradient(
              center: Alignment.topRight,
              radius: 1.1,
              colors: [t.heroBrillo, t.heroBrillo.withValues(alpha: 0)],
            ),
          ),
          child: Padding(
            padding: const EdgeInsets.all(Espacio.s5),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                ExcludeSemantics(
                  child: Icon(
                    IconosDeMarca.tramiteListo,
                    size: Espacio.s7 - Espacio.s2,
                    color: t.heroTexto,
                  ),
                ),
                const SizedBox(height: Espacio.s3),
                ExcludeSemantics(
                  child: Text(
                    titulo,
                    style: Tipo.titulo1.copyWith(color: t.heroTexto),
                  ),
                ),
                if (detalle.isNotEmpty) ...[
                  const SizedBox(height: Espacio.s1),
                  ExcludeSemantics(
                    child: Text(
                      detalle,
                      style: Tipo.cuerpoChico.copyWith(color: t.heroTexto2),
                    ),
                  ),
                ],
                const SizedBox(height: Espacio.s4),
                if (ocultarImporte)
                  ExcludeSemantics(
                    child: Text(
                      '${prefijoDe(moneda)} ••••••',
                      style: Tipo.cifraSaldo.copyWith(color: t.heroTexto),
                    ),
                  )
                else
                  FittedBox(
                    fit: BoxFit.scaleDown,
                    alignment: Alignment.centerLeft,
                    child: Monto(
                      monto: monto,
                      moneda: moneda,
                      etiqueta: 'Entrega recibida',
                      estilo: Tipo.cifraSaldo.copyWith(color: t.heroTexto),
                    ),
                  ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
