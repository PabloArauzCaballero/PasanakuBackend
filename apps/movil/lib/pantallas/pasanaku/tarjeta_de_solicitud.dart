import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/avatar.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/fecha.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moviles/mostrar_snackbar.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'decision_de_solicitud.dart';
import 'dominio/solicitudes_del_grupo.dart';
import 'textos_enlace_del_grupo.dart';

/// Un pedido para unirse, con sus dos decisiones.
class TarjetaDeSolicitud extends ConsumerStatefulWidget {
  const TarjetaDeSolicitud({
    super.key,
    required this.grupoId,
    required this.solicitud,
  });
  final String grupoId;
  final SolicitudDeIngreso solicitud;

  @override
  ConsumerState<TarjetaDeSolicitud> createState() => _Estado();
}

class _Estado extends ConsumerState<TarjetaDeSolicitud> {
  bool? _decidiendo;

  Future<void> _decidir(bool aceptar) async {
    if (_decidiendo != null) return;
    setState(() => _decidiendo = aceptar);
    final recomienda = widget.solicitud.loResuelveElEquipo == true;
    try {
      await ref.read(
        recomienda ? recomendarSolicitudProvider : decidirSolicitudProvider,
      )(widget.solicitud.solicitudId, aceptar: aceptar);
      if (!mounted) return;
      mostrarSnackbar(
        context,
        recomienda
            ? TextosEnlaceDelGrupo.recomendacionEnviada
            : aceptar
            ? TextosEnlaceDelGrupo.aceptada
            : TextosEnlaceDelGrupo.rechazada,
      );
      ref.invalidate(solicitudesDelGrupoProvider(widget.grupoId));
    } on Object catch (e) {
      if (mounted) {
        // Pudo haber entrado aunque la respuesta no llegara: la lista dice cómo quedó.
        ref.invalidate(solicitudesDelGrupoProvider(widget.grupoId));
        mostrarSnackbar(
          context,
          e is ErrorPresentable
              ? e.mensaje
              : 'No pudimos guardar tu decisión. Probá de nuevo.',
        );
      }
    } finally {
      if (mounted) setState(() => _decidiendo = null);
    }
  }

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final s = widget.solicitud;
    final nombre = s.nombreVisible ?? TextosEnlaceDelGrupo.sinNombre;
    // Un día de calendario: se muestra con sus propios día, mes y año.
    final cuando = Fecha.formatearDia(s.fechaSolicitud.toLocal());
    return Tarjeta(
      etiqueta: 'Solicitud de $nombre',
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Row(
            children: [
              Avatar(nombre: nombre),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(nombre, style: Tipo.titulo3.copyWith(color: t.text)),
                    Text(
                      s.porEnlace == true
                          ? '${TextosEnlaceDelGrupo.porEnlace} · $cuando'
                          : TextosEnlaceDelGrupo.pidioEl(cuando),
                      style: Tipo.cuerpoChico.copyWith(color: t.text3),
                    ),
                  ],
                ),
              ),
            ],
          ),
          const SizedBox(height: Espacio.s3),
          Wrap(
            spacing: Espacio.s2,
            runSpacing: Espacio.s2,
            children: [
              if (TextosEnlaceDelGrupo.compatibilidad(s.puntaje)
                  case final afin?)
                ChipEstado(texto: afin, tono: Tono.info),
              ChipEstado(
                texto: TextosEnlaceDelGrupo.cuposPedidos(s.cuposSolicitados),
                tono: Tono.neutro,
              ),
            ],
          ),
          if (s.mensaje != null && s.mensaje!.trim().isNotEmpty) ...[
            const SizedBox(height: Espacio.s3),
            Container(
              padding: const EdgeInsets.all(Espacio.s3),
              decoration: BoxDecoration(
                color: t.surface2,
                borderRadius: BorderRadius.circular(Radios.md),
              ),
              child: Text(
                '«${s.mensaje!.trim()}»',
                style: Tipo.cuerpo.copyWith(color: t.text2),
              ),
            ),
          ],
          DecisionDeSolicitud(
            nombre: nombre,
            loResuelveElEquipo: s.loResuelveElEquipo == true,
            propuesta: s.propuestaDelOrganizador,
            propuestaEsTuya: s.propuestaEsTuya == true,
            decidiendo: _decidiendo,
            alDecidir: _decidir,
          ),
        ],
      ),
    );
  }
}
