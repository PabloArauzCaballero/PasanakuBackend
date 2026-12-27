import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'crear_grupo_rechazo_por_campo.dart';
import 'crear_grupo_textos.dart';
import 'pantalla_crear_grupo.dart';
import 'rechazo_al_crear.dart';
import 'textos_de_conversion.dart';
import 'textos.dart';

/// El pie del asistente «Crear grupo»: el rechazo arriba de la acción (siempre visible), «Continuar»
/// o «Crear grupo» según el paso, y «Volver al paso anterior». Extraído de `FormularioCrearGrupo`
/// para respetar el tope de 200 líneas por archivo (H6.S2.M3).
class AccionesDeCrearGrupo extends StatelessWidget {
  const AccionesDeCrearGrupo({
    super.key,
    required this.paso,
    required this.ultimo,
    required this.controles,
    required this.enviando,
    required this.rechazo,
    required this.enCampo,
    required this.onEnviar,
  });
  final int paso;
  final bool ultimo;
  final PantallaCrearGrupoControles controles;
  final bool enviando;
  final Object? rechazo;
  final ErroresDeCampo enCampo;
  final Future<void> Function() onEnviar;

  @override
  Widget build(BuildContext context) {
    final r = rechazo;
    final marcado = enCampo != sinErroresDeCampo;
    final motivo = paso > 0
        ? null
        : !controles.nombreYMontoListos
        ? TextosCrearGrupo.continuarBloqueado
        : controles.topeListo
        ? null
        : TextosCrearGrupo.topeBloqueado;
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        // Carril H3: el rechazo se dice arriba de la acción, siempre visible. El que marcó un campo se va al
        // corregirlo; el que no llegó a marcar ninguno se explica acá.
        if (r != null && (marcado || !controles.rechazoMarcado))
          RechazoAlCrear(error: r, enElFormulario: marcado),
        BarraDeAccion(
          hijo: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              if (!ultimo)
                Boton(
                  texto: TextosCrearGrupo.continuar,
                  variante: BotonVariante.primario,
                  expandido: true,
                  // Un botón apagado dice por qué (pasanaku-diseno §4).
                  motivoDeBloqueo: motivo,
                  onPressed: motivo != null
                      ? null
                      : () => controles.paso = paso + 1,
                )
              else
                Boton(
                  texto: TextosPasanaku.crearGrupoBoton,
                  variante: BotonVariante.primario,
                  expandido: true,
                  cargando: enviando,
                  motivoDeBloqueo: controles.completo
                      ? null
                      : TextosDeConversion.crearBloqueado,
                  onPressed: controles.completo ? onEnviar : null,
                ),
              if (paso > 0) ...[
                const SizedBox(height: Espacio.s2),
                Boton(
                  texto: TextosCrearGrupo.atras,
                  variante: BotonVariante.fantasma,
                  expandido: true,
                  onPressed: enviando ? null : () => controles.paso = paso - 1,
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}
