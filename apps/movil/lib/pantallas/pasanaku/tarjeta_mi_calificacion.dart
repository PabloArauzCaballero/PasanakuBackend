import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/moleculas/fila_de_dato.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_del_orden_de_cobro.dart';
import 'titulo_con_icono.dart';

/// «Mi calificación» (CU-137): la calificación congelada con la que se fijó MI turno,
/// solo la propia (`ordenDeCobro.miCalificacion`). Sin historial, el servidor manda
/// `puntaje` nulo y la tarjeta dice por qué fui al final, sin mostrar un cero.
class TarjetaMiCalificacion extends StatelessWidget {
  const TarjetaMiCalificacion({super.key, required this.calificacion});
  final MiCalificacion calificacion;

  /// Solo si el servidor la manda: falta en un orden anterior y para quien recibió el
  /// cupo después de iniciado el grupo.
  static MiCalificacion? de(DetalleDelGrupo d) =>
      d.ordenDeCobro?.miCalificacion;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final c = calificacion;
    final puntaje = c.puntaje;
    return Tarjeta(
      child: Column(
        key: const ValueKey('mi-calificacion'),
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const TituloConIcono(
            titulo: TextosDelOrdenDeCobro.miCalificacion,
            icono: IconosDeMarca.estrella,
            tinte: Tinte.miel,
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosDelOrdenDeCobro.soloVos,
            style: Tipo.cuerpoChico.copyWith(color: t.text3),
          ),
          const SizedBox(height: Espacio.s3),
          Text(
            TextosDelOrdenDeCobro.miTurno(c.turno),
            style: Tipo.titulo3.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s2),
          if (!c.tieneHistorial || puntaje == null)
            const Alerta(
              titulo: TextosDelOrdenDeCobro.sinHistorial,
              tono: Tono.info,
            )
          else ...[
            FilaDeDato(
              etiqueta: TextosDelOrdenDeCobro.calificacionAlIniciar,
              valor: TextosDelOrdenDeCobro.cifra(puntaje),
            ),
            if (c.factores.isNotEmpty) ...[
              const SizedBox(height: Espacio.s2),
              Text(
                TextosDelOrdenDeCobro.queLaExplica,
                style: Tipo.etiqueta.copyWith(color: t.text3),
              ),
              for (final f in c.factores) _Factor(factor: f),
            ],
          ],
        ],
      ),
    );
  }
}

class _Factor extends StatelessWidget {
  const _Factor({required this.factor});
  final FactorDeMiCalificacion factor;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final nombre = TextosDelOrdenDeCobro.factor(factor.codigo);
    final valor = TextosDelOrdenDeCobro.cifra(
      factor.contribucion,
      conSigno: true,
    );
    return MergeSemantics(
      child: Padding(
        padding: const EdgeInsets.symmetric(vertical: Espacio.s1),
        child: Row(
          children: [
            Expanded(
              child: Text(nombre, style: Tipo.cuerpo.copyWith(color: t.text)),
            ),
            // El signo va escrito: no se distingue suma de resta solo por color.
            Text(
              valor,
              style: Tipo.cuerpo.copyWith(
                color: t.text,
                fontFeatures: const [FontFeature.tabularFigures()],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
