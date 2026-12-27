import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos_del_traspaso.dart';

/// La puerta a «Traspasar mi cupo» (CU-64), en la pantalla del grupo. Solo aparece a
/// quien ocupa un cupo ya firmado en un grupo que sigue vivo; si además puede o no
/// traspasarlo (deuda, entrante, votación, turno ya cobrado) lo decide el servidor al
/// confirmar, y la pantalla del traspaso lo explica.
///
/// Se monta desde un único punto (`VistaDelGrupo`) y decide sola si se muestra: la
/// integración con la web de escritorio (#589) solo elige en qué columna va. Volvió
/// con CORR-C: al retirar la subasta (`d445f620e`) su puerta se fue y esta no volvió.
///
/// REV-C R-C-01: CU-64 solo admite un cupo `OCUPADO` (`TraspasoAdmisible.java:27`). Un
/// integrante `PENDIENTE_FIRMA` tiene el cupo `RESERVADO`, y en un grupo terminado no
/// queda nada que traspasar: mostrar la puerta ahí llevaba a tres pasos que terminan
/// en AP-CU64-01.
class AccesoAlTraspaso extends StatelessWidget {
  const AccesoAlTraspaso({super.key, required this.detalle});
  final DetalleDelGrupo detalle;

  /// Grupos en los que ya no hay turnos por delante. SUSPENDIDO no está: el servidor no
  /// mira el estado del grupo para traspasar, así que la puerta no lo adelanta.
  static const estadosTerminados = {
    'FINALIZADO',
    'CANCELADO',
    'DISUELTO_ANTICIPADAMENTE',
  };

  @override
  Widget build(BuildContext context) {
    if (estadosTerminados.contains(detalle.estado)) {
      return const SizedBox.shrink();
    }
    final mio = detalle.integrantes
        .where(
          (i) =>
              i.soyYo &&
              i.cupoId != null &&
              i.estado == IntegranteDelGrupoEstadoEnum.FIRMADO,
        )
        .firstOrNull;
    if (mio == null) return const SizedBox.shrink();
    final t = Tokens.of(context);
    // Lo dice el servidor (`TRASPASO_DE_CUPO_HABILITADO`); si no lo dice, es que no.
    final disponible = detalle.traspasoDisponible ?? false;
    final texto = disponible
        ? TextosDelTraspaso.accesoDetalle
        : TextosDelTraspaso.noDisponible;
    return Padding(
      padding: const EdgeInsets.only(bottom: Espacio.s3),
      child: Tarjeta(
        key: const ValueKey('traspasar-mi-cupo'),
        etiqueta: '${TextosDelTraspaso.titulo}. $texto',
        onTap: disponible
            ? () => context.push(
                '/pasanaku/grupos/${detalle.grupoId}/cupos/${mio.cupoId}/traspaso',
              )
            : null,
        child: Row(
          children: [
            Icon(IconosDeMarca.movimientos, color: t.brandTexto),
            const SizedBox(width: Espacio.s3),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text(
                    TextosDelTraspaso.titulo,
                    style: Tipo.cuerpoFuerte.copyWith(color: t.text),
                  ),
                  Text(texto, style: Tipo.cuerpoChico.copyWith(color: t.text2)),
                ],
              ),
            ),
            if (disponible) Icon(IconosDeMarca.seguir, color: t.text3),
          ],
        ),
      ),
    );
  }
}
