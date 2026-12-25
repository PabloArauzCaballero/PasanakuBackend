import 'package:flutter/material.dart';

import 'pantalla_mi_estado.dart';
import 'pantalla_mis_grupos.dart';

/// La pestaña «Grupos». Con `participante` y `usuario` en la ruta (al tocar una tarjeta o
/// desde un aviso) abre el estado de ESE grupo; sin ellos muestra la lista de mis grupos,
/// una tarjeta por grupo (B36: antes pedía ids vacíos y mostraba solo el primero).
class PantallaMiEstadoDeLaSesion extends StatelessWidget {
  const PantallaMiEstadoDeLaSesion({
    super.key,
    this.participanteId,
    this.usuarioId,
    this.grupoId,
    this.nombreDelGrupo,
  });
  final String? participanteId;
  final String? usuarioId;
  final String? grupoId;
  final String? nombreDelGrupo;

  @override
  Widget build(BuildContext context) {
    final p = participanteId;
    final u = usuarioId;
    if (p != null && p.isNotEmpty && u != null && u.isNotEmpty) {
      return PantallaMiEstado(
        participanteId: p,
        usuarioId: u,
        grupoId: grupoId,
        nombreDelGrupo: nombreDelGrupo,
      );
    }
    return const PantallaMisGrupos();
  }
}
