import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/moleculas/barra_de_accion.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'crear_grupo_textos.dart';
import 'pantalla_crear_grupo.dart';
import 'rechazo_al_crear.dart';
import 'crear_grupo_rechazo_por_campo.dart';
import 'textos_de_conversion.dart';
import 'textos.dart';

/// El pie fijo del asistente de «Crear grupo»: el rechazo (siempre visible arriba de la
/// acción), «Continuar» o «Crear grupo» según el paso, y «Atrás» que conserva lo escrito.
class PieDelAsistenteDeGrupo extends StatelessWidget {
  const PieDelAsistenteDeGrupo({
    super.key,
    required this.rechazo,
    required this.paso,
    required this.estado,
    required this.controles,
    required this.onEnviar,
  });
  final Object? rechazo;
  final int paso;
  final AsyncValue<dynamic> estado;
  final PantallaCrearGrupoControles controles;
  final Future<void> Function() onEnviar;

  @override
  Widget build(BuildContext context) {
    final ultimo = paso == TextosCrearGrupo.pasos.length - 1;
    final rechazo = this.rechazo;
    return Column(
      mainAxisSize: MainAxisSize.min,
      children: [
        // Carril H3: el rechazo se dice arriba de la acción, siempre visible.
        if (rechazo != null)
          RechazoAlCrear(
            error: rechazo,
            enElFormulario: senalaUnCampo(rechazo),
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
                  cargando: estado.isLoading,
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
                  onPressed: estado.isLoading
                      ? null
                      : () => controles.paso = paso - 1,
                ),
              ],
            ],
          ),
        ),
      ],
    );
  }
}
