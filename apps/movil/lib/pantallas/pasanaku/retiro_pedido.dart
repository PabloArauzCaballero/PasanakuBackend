import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/organismos/estado_de_tramite.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'reparto/dominio/lo_que_me_corresponde.dart' show rutaDeRepartos;
import 'textos.dart';
import 'textos_de_tramites_del_grupo.dart';

/// El retiro quedó pedido: cómo quedó con el grupo y, si algo vuelve, dónde seguirlo.
class RetiroPedido extends StatelessWidget {
  const RetiroPedido({super.key, required this.posicion});

  /// `ACREEDORA`, `DEUDORA` o `NEUTRA`, tal como la calculó el servidor.
  final String posicion;

  @override
  Widget build(BuildContext context) {
    final debe = posicion == 'DEUDORA';
    return SingleChildScrollView(
      padding: const EdgeInsets.all(Espacio.s4),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          EstadoDeTramite(
            icono: debe ? IconosDeMarca.estadoAviso : IconosDeMarca.verificada,
            tono: debe ? Tono.aviso : Tono.ok,
            titulo: TextosDeTramitesDelGrupo.posicionDeRetiro(posicion),
            detalle: switch (posicion) {
              'ACREEDORA' => TextosPasanaku.posicionAcreedora,
              'DEUDORA' => TextosPasanaku.posicionDeudora,
              _ => TextosPasanaku.posicionNeutra,
            },
          ),
          if (posicion == 'ACREEDORA') ...[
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
