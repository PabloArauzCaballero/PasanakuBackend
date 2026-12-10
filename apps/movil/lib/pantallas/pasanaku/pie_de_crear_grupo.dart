import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import 'crear_grupo_rechazo_por_campo.dart';
import 'crear_grupo_textos.dart';
import 'pantalla_crear_grupo.dart';
import 'rechazo_al_crear.dart';
import 'textos.dart';
import 'textos_de_conversion.dart';

/// El pie anclado de «Crear grupo»: el rechazo (si hay), «Continuar» o «Crear grupo» y «Atrás».
class PieDeCrearGrupo extends StatelessWidget {
  const PieDeCrearGrupo({
    super.key,
    required this.rechazo,
    required this.controles,
    required this.cargando,
    required this.onEnviar,
  });
  final Object? rechazo;
  final PantallaCrearGrupoControles controles;
  final bool cargando;
  final Future<void> Function() onEnviar;

  @override
  Widget build(BuildContext context) {
    final paso = controles.paso;
    final ultimo = paso == TextosCrearGrupo.pasos.length - 1;
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        // Carril H3: el rechazo se dice arriba de la acción, siempre visible.
        if (rechazo != null)
          RechazoAlCrear(
            error: rechazo!,
            enElFormulario: senalaUnCampo(rechazo!),
          ),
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
                  motivoDeBloqueo: paso == 0 && !controles.nombreYMontoListos
                      ? TextosCrearGrupo.continuarBloqueado
                      : null,
                  onPressed: paso == 0 && !controles.nombreYMontoListos
                      ? null
                      : () => controles.paso = paso + 1,
                )
              else
                Boton(
                  texto: TextosPasanaku.crearGrupoBoton,
                  variante: BotonVariante.primario,
                  expandido: true,
                  cargando: cargando,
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
                  onPressed: cargando ? null : () => controles.paso = paso - 1,
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}
