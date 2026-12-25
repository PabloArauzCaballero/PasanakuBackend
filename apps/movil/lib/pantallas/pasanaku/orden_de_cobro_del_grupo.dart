import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tinte.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'textos_del_orden_de_cobro.dart';
import 'textos_detalle_del_grupo.dart';
import 'titulo_con_icono.dart';

/// «Orden de cobro» del grupo ya iniciado (CU-137, grupos 2.0.0): quién cobra en qué
/// turno y con qué criterio se fijó. El orden es el que manda el servidor en
/// `integrantes[].turno`; la app no recalcula ni desempata nada. Solo nombres y turnos:
/// el puntaje de los demás no viaja (regla 90.2.8).
class OrdenDeCobroDelGrupo extends StatelessWidget {
  const OrdenDeCobroDelGrupo({super.key, required this.detalle});
  final DetalleDelGrupo detalle;

  /// Solo cuando el grupo ya tiene turnos (`ordenDeCobro` viene al iniciarlo).
  static bool aplica(DetalleDelGrupo d) => d.ordenDeCobro != null;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final orden = detalle.ordenDeCobro!;
    final porCalificacion =
        orden.criterio == OrdenDeCobroCriterioEnum.CALIFICACION;
    final asignado = orden.asignadoEn;
    final filas = detalle.integrantes.where((i) => i.turno != null).toList()
      ..sort((a, b) => a.turno!.compareTo(b.turno!));
    return Tarjeta(
      child: Column(
        key: const ValueKey('orden-de-cobro'),
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          const TituloConIcono(
            titulo: TextosDelOrdenDeCobro.titulo,
            icono: IconosDeMarca.turnos,
            tinte: Tinte.cielo,
          ),
          const SizedBox(height: Espacio.s2),
          Text(
            porCalificacion
                ? TextosDelOrdenDeCobro.porCalificacion
                : TextosDelOrdenDeCobro.metodoAnterior,
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            [
              if (asignado != null)
                TextosDelOrdenDeCobro.fijadoEl(
                  Fecha.formatear(
                    asignado.toUtc().toIso8601String(),
                    conHora: false,
                  ),
                ),
              TextosDelOrdenDeCobro.inamovible,
            ].join(' '),
            style: Tipo.cuerpoChico.copyWith(color: t.text3),
          ),
          const SizedBox(height: Espacio.s3),
          for (final i in filas) _FilaDelOrden(integrante: i),
        ],
      ),
    );
  }
}

class _FilaDelOrden extends StatelessWidget {
  const _FilaDelOrden({required this.integrante});
  final IntegranteDelGrupo integrante;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final turno = integrante.turno!;
    final nombre = integrante.nombre ?? TextosDelOrdenDeCobro.sinNombre;
    final yo = integrante.soyYo;
    return Semantics(
      label: TextosDelOrdenDeCobro.etiquetaDeFila(turno, nombre, yo),
      excludeSemantics: true,
      child: Container(
        key: ValueKey('orden-turno-$turno'),
        constraints: const BoxConstraints(minHeight: Espacio.s7),
        padding: const EdgeInsets.symmetric(
          horizontal: Espacio.s3,
          vertical: Espacio.s2,
        ),
        margin: const EdgeInsets.only(bottom: Espacio.s1),
        decoration: BoxDecoration(
          color: yo ? t.surface2 : null,
          border: Border.all(
            color: yo ? t.accent : t.border,
            width: Borde.fino,
          ),
          borderRadius: BorderRadius.circular(Radios.md),
        ),
        child: Row(
          children: [
            SizedBox(
              width: Espacio.s7,
              child: Text(
                '$turno.º',
                style: Tipo.etiqueta.copyWith(
                  color: t.text,
                  fontFeatures: const [FontFeature.tabularFigures()],
                ),
              ),
            ),
            Expanded(
              child: Text(
                nombre,
                style: Tipo.cuerpo.copyWith(color: t.text),
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
              ),
            ),
            // «Tú» en texto, no solo el borde de color (regla 95.4.6).
            if (yo)
              Text(
                TextosDetalleDelGrupo.vos,
                style: Tipo.etiqueta.copyWith(color: t.accentTexto),
              ),
          ],
        ),
      ),
    );
  }
}
