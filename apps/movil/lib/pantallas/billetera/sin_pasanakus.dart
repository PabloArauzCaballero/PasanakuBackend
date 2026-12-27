import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import 'textos.dart';

/// Sin grupos todavía: el vacío vende la primera acción (ADR-053, rediseño bancario).
/// Unirse va primero: casi todo el que llega lo hace porque alguien lo invitó.
class SinPasanakus extends StatelessWidget {
  const SinPasanakus({super.key});

  @override
  Widget build(BuildContext context) => Tarjeta(
    child: EstadoVacio(
      icono: IconosDeMarca.grupos,
      titulo: TextosBilletera.tituloSinPasanakus,
      mensaje: TextosBilletera.sinPasanakus,
      accion: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        children: [
          Boton(
            texto: TextosBilletera.unirmeAUnGrupo,
            icono: IconosDeMarca.escanearQr,
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: () => context.push('/pasanaku/unirse-a-un-grupo'),
          ),
          const SizedBox(height: Espacio.s2),
          Boton(
            texto: TextosBilletera.crearUnGrupo,
            icono: IconosDeMarca.agregar,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => context.push('/pasanaku/grupos/nuevo'),
          ),
        ],
      ),
    ),
  );
}
