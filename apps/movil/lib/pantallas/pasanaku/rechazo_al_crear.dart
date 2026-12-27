import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/errores.dart';
import 'package:aportaya_diseno/moleculas/alerta.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'crear_grupo_rechazo_por_campo.dart';
import 'crear_grupo_textos.dart';
import 'errores_de_etapa_e_inicio.dart';

/// El rechazo de crear grupo, en lenguaje humano y con la traza para soporte.
///
/// Si el rechazo señala un campo (`enElFormulario`), el motivo ya está en ese campo
/// (regla 95.3.2): acá solo se avisa que hay algo marcado arriba, sin repetirlo.
class RechazoAlCrear extends StatelessWidget {
  const RechazoAlCrear({
    super.key,
    required this.error,
    this.enElFormulario = false,
  });
  final Object error;
  final bool enElFormulario;

  @override
  Widget build(BuildContext context) {
    final presentable = error is ErrorPresentable
        ? error as ErrorPresentable
        : null;
    final traza = presentable?.trazaId;
    return Padding(
      padding: const EdgeInsets.fromLTRB(Espacio.s4, Espacio.s2, Espacio.s4, 0),
      child: Alerta(
        // La etapa mínima y sus desbloqueos (AP-CU20-07/08) dicen qué cambiar.
        titulo: enElFormulario
            ? (esDeEtapa(error)
                  ? TextosCrearGrupo.revisaLoMarcado
                  : TextosCrearGrupo.revisaElCampo)
            : mensajeDeEtapaOInicio(error) ??
                  presentable?.mensaje ??
                  'No pudimos crear el grupo. Probá de nuevo en un momento.',
        detalle: traza == null || traza.isEmpty
            ? null
            : 'Código de seguimiento: $traza',
        tono: Tono.error,
      ),
    );
  }
}
