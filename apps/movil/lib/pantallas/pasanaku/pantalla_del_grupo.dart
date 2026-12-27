import 'package:aportaya_diseno/moviles/lista_con_refresco_de_marca.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'abrir_mi_grupo.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:aportaya_diseno/organismos/pantalla_con_cabecera.dart';

import '../../navegacion/escritorio/corte.dart';
import '../escritorio/columnas_del_grupo.dart';
import 'dominio/detalle_del_grupo.dart';
import 'aporte/acceso_al_aporte.dart';
import 'aporte/dominio/proveedores_de_obligaciones.dart';
import 'seccion_del_grupo.dart';
import 'textos_detalle_del_grupo.dart';

/// La pantalla de un grupo (2026-10-20): lo que antes era solo «mi estado» ahora
/// muestra el grupo entero —resumen, integrantes, firma y orden de cobro—. Deslizar hacia
/// abajo vuelve a preguntar.
class PantallaDelGrupo extends ConsumerWidget {
  const PantallaDelGrupo({
    super.key,
    required this.grupoId,
    this.nombre,
    this.participanteId,
    this.usuarioId,
  });
  final String grupoId;
  final String? nombre;
  final String? participanteId;
  final String? usuarioId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    // UX-M-19: el nombre del servidor manda; el de la ruta sirve mientras carga.
    final detalle = ref.watch(detalleDelGrupoProvider(grupoId)).value;
    final aporte = AccesoAlAporte(
      participanteId: participanteId ?? '',
      sinEmpezar: const {
        'BORRADOR',
        'ABIERTO_A_INSCRIPCION',
      }.contains(detalle?.estado),
    );
    final titulo = [
      detalle?.nombre,
      nombre,
    ].firstWhere((n) => n != null && n.trim().isNotEmpty, orElse: () => null);
    return Scaffold(
      // Cabecera grande que se compacta al desplazar (ADR-053, H4.S2.M6).
      body: PantallaConCabecera(
        titulo: titulo ?? TextosDetalleDelGrupo.tituloPorDefecto,
        heroe: etiquetaDeHeroeDelGrupo(grupoId),
        cuerpo: SafeArea(
          top: false,
          child: ListaConRefrescoDeMarca(
            // R3-27: recargar también vuelve a pedir la cuota del acceso al aporte.
            alRefrescar: () {
              final p = participanteId;
              if (p != null && p.isNotEmpty) {
                ref.invalidate(obligacionesAbiertasProvider(p));
              }
              return ref.refresh(detalleDelGrupoProvider(grupoId).future);
            },

            padding: const EdgeInsets.all(Espacio.s4),
            children: [
              // UX-M-01: desde el grupo, pagar la cuota es la acción principal.
              // H7: en escritorio, el botón de pagar no cruza las dos columnas.
              if (esEscritorio(context))
                SoloColumnaPrincipal(hijo: aporte)
              else
                aporte,
              SeccionDelGrupo(grupoId: grupoId),
            ],
          ),
        ),
      ),
    );
  }
}
