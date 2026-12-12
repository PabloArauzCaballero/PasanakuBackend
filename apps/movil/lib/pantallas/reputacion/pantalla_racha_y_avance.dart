import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/tarjeta_de_racha.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/racha_y_avance.dart';
import 'partes_de_racha.dart';
import 'textos_de_racha.dart';

/// La racha propia, las insignias y cómo va el grupo («8 de 10 pagaron»), con los cuatro estados:
/// cargando, con datos, vacío y error accionable. Ni el estado ni el avance se transmiten solo por
/// color: cada uno lleva su texto.
class PantallaRachaYAvance extends ConsumerWidget {
  const PantallaRachaYAvance({super.key, required this.grupoId});
  final String grupoId;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final datos = ref.watch(rachaYAvanceProvider(grupoId));
    return Scaffold(
      body: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: Espacio.s4),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              const CabeceraDeSeccion(titulo: TextosDeRacha.titulo),
              Expanded(
                child: EstadoDePantalla<RachaYAvance>(
                  valor: datos,
                  etiquetaDeCarga: TextosDeRacha.cargando,
                  tituloVacio: TextosDeRacha.tituloVacio,
                  mensajeVacio: TextosDeRacha.vacio,
                  iconoVacio: IconosDeMarca.reputacion,
                  vacio: (d) => d.vacio,
                  reintentar: () =>
                      ref.invalidate(rachaYAvanceProvider(grupoId)),
                  exito: (d) => _Contenido(datos: d),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _Contenido extends StatelessWidget {
  const _Contenido({required this.datos});
  final RachaYAvance datos;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return ListView(
      padding: const EdgeInsets.only(top: Espacio.s4, bottom: Espacio.s6),
      children: [
        if (datos.racha != null)
          TarjetaDeRacha(
            meses: datos.racha!.meses,
            hito: datos.racha!.hito,
            rota: datos.racha!.rota,
          ),
        if (datos.hayAvance) ...[
          const SizedBox(height: Espacio.s4),
          TarjetaDeAvanceDelGrupo(avance: datos.avance!),
        ],
        if (datos.insignias.isNotEmpty) ...[
          const SizedBox(height: Espacio.s5),
          Semantics(
            header: true,
            child: Text(
              TextosDeRacha.seccionInsignias,
              style: Tipo.cuerpoFuerte.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s3),
          for (final i in datos.insignias) ...[
            FilaDeInsignia(insignia: i),
            const SizedBox(height: Espacio.s2),
          ],
        ],
      ],
    );
  }
}
