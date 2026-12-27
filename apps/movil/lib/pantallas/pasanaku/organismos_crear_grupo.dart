import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/moleculas/barra_de_pasos.dart';
import 'package:aportaya_diseno/moleculas/cuerpo_con_pie.dart';
import 'package:aportaya_diseno/moleculas/intro_de_pantalla.dart';
import 'package:aportaya_diseno/moleculas/item_pasanaku.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'acciones_de_crear_grupo.dart';
import 'crear_grupo_rechazo_por_campo.dart';
import 'crear_grupo_resumen.dart';
import 'crear_grupo_textos.dart';
import 'grupo_creado.dart';
import 'pantalla_crear_grupo.dart';
import 'pasos_crear_grupo.dart';
import 'textos_de_conversion.dart';
import 'tope_del_recargo.dart';

/// El formulario, como conversación: una pregunta por bloque, las opciones
/// excluyentes como tarjetas elegibles, y la acción anclada abajo para que no haya
/// que desplazarse hasta el final para descubrir que existe.
class FormularioCrearGrupo extends StatelessWidget {
  const FormularioCrearGrupo({
    super.key,
    required this.estado,
    required this.resultado,
    required this.onEnviar,
    required this.controles,
  });
  final AsyncValue<dynamic> estado;
  final dynamic resultado;
  final Future<void> Function() onEnviar;
  final PantallaCrearGrupoControles controles;

  @override
  Widget build(BuildContext context) {
    if (resultado != null) {
      return GrupoCreado(
        grupoId: '${resultado.grupoId}',
        fondoPorPeriodo: resultado.fondoPorPeriodo as String,
      );
    }
    return StatefulBuilder(
      builder: (context, setState) {
        final rechazo = estado.hasError && !estado.isLoading
            ? estado.error
            : null;
        final enCampo = erroresDeCampo(
          rechazo,
          monto: controles.monto,
          cupos: controles.cupos,
          tope: leerTope(controles.tope.text).monto,
        );
        final resumen = resumenDelGrupo(
          cupos: controles.cupos,
          monto: controles.monto,
          periodicidad: controles.periodicidad,
          inicio: controles.fechaDeInicio,
        );
        final paso = controles.paso;
        final ultimo = paso == TextosCrearGrupo.pasos.length - 1;
        // UX-M-14: con texto > 1,3× el pie (rechazo + acción) entra al desplazamiento.
        return CuerpoConPie(
          relleno: const EdgeInsets.fromLTRB(
            Espacio.s4,
            Espacio.s3,
            Espacio.s4,
            Espacio.s5,
          ),
          cuerpo: [
            BarraDePasos(
              total: TextosCrearGrupo.pasos.length,
              actual: paso + 1,
              nombre: TextosCrearGrupo.pasos[paso],
            ),
            const SizedBox(height: Espacio.s4),
            // Qué se arma acá y qué pasa después, antes de la primera pregunta.
            if (paso == 0)
              const IntroDePantalla(
                icono: IconosDeMarca.grupos,
                titulo: TextosDeConversion.crearTitulo,
                explicacion: TextosDeConversion.crearExplicacion,
              ),
            // Vista previa: así se va a ver el grupo en «Mis grupos» (rueda de tantos turnos
            // como cupos). Solo refleja lo que se escribe; no calcula nada.
            ItemPasanaku(
              nombre: controles.nombre.text.trim().isEmpty
                  ? TextosDeConversion.vistaPreviaSinNombre
                  : controles.nombre.text.trim(),
              rol: TextosDeConversion.vistaPreviaRol,
              avance: 0,
              estado: TextosDeConversion.vistaPreviaEstado,
              tono: Tono.info,
              turnos: controles.cupos,
            ),
            const SizedBox(height: Espacio.s5),
            if (paso == 0)
              ...pasoNombreYAporte(controles, enCampo, () => setState(() {}))
            else if (paso == 1)
              ...pasoPlan(controles, enCampo, () => setState(() {}))
            else
              ...pasoRevision(context, controles, resumen),
          ],
          pie: AccionesDeCrearGrupo(
            paso: paso,
            ultimo: ultimo,
            controles: controles,
            enviando: estado.isLoading,
            rechazo: rechazo,
            enCampo: enCampo,
            onEnviar: onEnviar,
          ),
        );
      },
    );
  }
}
