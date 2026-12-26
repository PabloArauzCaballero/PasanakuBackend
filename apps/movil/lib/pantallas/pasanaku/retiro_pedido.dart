import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'como_quedarias.dart';
import 'dominio/previa_de_retiro.dart';
import 'reparto/dominio/lo_que_me_corresponde.dart' show rutaDeRepartos;
import 'textos.dart';
import 'textos_de_tramites_del_grupo.dart';

/// El retiro quedó pedido: cómo quedó con el grupo y, si algo vuelve, dónde seguirlo. Dice lo mismo que la
/// cuenta que la persona confirmó: el servidor no retira si esa cuenta cambió (AP-CU65-08).
class RetiroPedido extends StatelessWidget {
  const RetiroPedido({
    super.key,
    required this.posicion,
    required this.loQueVio,
  });

  /// `ACREEDORA`, `DEUDORA` o `NEUTRA`, tal como la calculó el servidor.
  final String posicion;
  final PreviaDeRetiro loQueVio;

  @override
  Widget build(BuildContext context) {
    final debe = posicion == 'DEUDORA';
    // El servidor llama acreedora también a quien se va sin haber aportado nada: eso es quedar en cero.
    final vuelve = debe ? null : ComoQuedarias.importeDe(loQueVio);
    return SingleChildScrollView(
      padding: const EdgeInsets.all(Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          EstadoDeTramite(
            icono: debe ? IconosDeMarca.estadoAviso : IconosDeMarca.verificada,
            tono: debe ? Tono.aviso : Tono.ok,
            titulo: debe
                ? TextosDeTramitesDelGrupo.conDeuda
                : vuelve == null
                ? TextosDeTramitesDelGrupo.enCero
                : TextosDeTramitesDelGrupo.aTuFavor,
            detalle: debe
                ? TextosPasanaku.posicionDeudora
                : vuelve == null
                ? TextosPasanaku.posicionNeutra
                : '${TextosDeTramitesDelGrupo.teDevolvemos(vuelve, exacto: loQueVio.momento == PreviaDeRetiroMomentoEnum.AL_INSTANTE)}. '
                      '${ComoQuedarias.detalleDe(loQueVio)}',
          ),
          if (vuelve != null) ...[
            const SizedBox(height: Espacio.s4),
            Boton(
              texto: TextosDeTramitesDelGrupo.verQueMeCorresponde,
              expandido: true,
              onPressed: () => context.push(rutaDeRepartos),
            ),
          ],
        ],
      ),
    );
  }
}
