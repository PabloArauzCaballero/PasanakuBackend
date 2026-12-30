import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/solicitudes_del_grupo.dart';
import 'tarjeta_de_solicitud.dart';
import 'textos_enlace_del_grupo.dart';

/// «Quién pidió unirse» (CU-68): el organizador ve cada pedido —con el nombre visible de
/// la persona— y lo acepta o lo rechaza. Deslizar hacia abajo vuelve a preguntar.
class PantallaSolicitudesDelGrupo extends ConsumerWidget {
  const PantallaSolicitudesDelGrupo({super.key, required this.grupoId});
  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final solicitudes = ref.watch(solicitudesDelGrupoProvider(grupoId));
    return Scaffold(
      body: SafeArea(
        child: ListaConRefrescoDeMarca(
          alRefrescar: () =>
              ref.refresh(solicitudesDelGrupoProvider(grupoId).future),

          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          children: [
            const CabeceraDeSeccion(
              titulo: TextosEnlaceDelGrupo.tituloSolicitudes,
            ),
            EstadoDePantalla<List<SolicitudDeIngreso>>(
              valor: solicitudes,
              mensajeVacio: TextosEnlaceDelGrupo.sinSolicitudes,
              tituloVacio: TextosEnlaceDelGrupo.tituloSinSolicitudes,
              iconoVacio: IconosDeMarca.solicitudes,
              vacio: (l) => l.isEmpty,
              reintentar: () =>
                  ref.invalidate(solicitudesDelGrupoProvider(grupoId)),
              exito: (lista) => Column(
                crossAxisAlignment: CrossAxisAlignment.stretch,
                children: [
                  for (final s in lista) ...[
                    TarjetaDeSolicitud(grupoId: grupoId, solicitud: s),
                    const SizedBox(height: Espacio.s3),
                  ],
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}
