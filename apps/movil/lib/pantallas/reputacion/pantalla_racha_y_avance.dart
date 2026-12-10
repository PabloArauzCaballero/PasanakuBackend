import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/atomos/progreso.dart';
import 'package:aportaya_diseno/moleculas/cabecera.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/moleculas/tarjeta_de_racha.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'dominio/racha_y_avance.dart';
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
        if (datos.avance != null) ...[
          const SizedBox(height: Espacio.s4),
          _AvanceDelGrupo(avance: datos.avance!),
        ],
        if (datos.insignias.isNotEmpty) ...[
          const SizedBox(height: Espacio.s5),
          Semantics(
            header: true,
            child: Text(
              TextosDeRacha.seccionInsignias,
              style: Tipo.titulo.copyWith(color: t.text),
            ),
          ),
          const SizedBox(height: Espacio.s3),
          for (final i in datos.insignias) ...[
            _FilaDeInsignia(insignia: i),
            const SizedBox(height: Espacio.s2),
          ],
        ],
      ],
    );
  }
}

class _AvanceDelGrupo extends StatelessWidget {
  const _AvanceDelGrupo({required this.avance});
  final AvanceDelGrupo avance;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Tarjeta(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Semantics(
            header: true,
            child: Text(
              TextosDeRacha.seccionAvance,
              style: Tipo.cuerpoChico.copyWith(color: t.text2),
            ),
          ),
          const SizedBox(height: Espacio.s1),
          Text(
            TextosDeRacha.pagaron(avance.pagaron, avance.total),
            style: Tipo.cifraGrande.copyWith(color: t.text),
          ),
          const SizedBox(height: Espacio.s3),
          Progreso(
            valor: avance.fraccion,
            etiqueta: TextosDeRacha.etiquetaProgreso,
          ),
          const SizedBox(height: Espacio.s3),
          Text(
            avance.completo
                ? TextosDeRacha.completo
                : TextosDeRacha.falta(avance.total - avance.pagaron),
            style: Tipo.cuerpoChico.copyWith(color: t.text2),
          ),
          if (!avance.completo) ...[
            const SizedBox(height: Espacio.s3),
            if (avance.faltanVisible && avance.faltan.isNotEmpty) ...[
              Text(
                TextosDeRacha.faltanTitulo,
                style: Tipo.cuerpoChico.copyWith(
                  color: t.text,
                  fontWeight: FontWeight.w600,
                ),
              ),
              const SizedBox(height: Espacio.s1),
              for (final alias in avance.faltan)
                Padding(
                  padding: const EdgeInsets.only(bottom: Espacio.s1),
                  child: Text(
                    alias,
                    style: Tipo.cuerpoChico.copyWith(color: t.text),
                  ),
                ),
            ] else if (!avance.faltanVisible)
              Text(
                TextosDeRacha.faltanOculto,
                style: Tipo.cuerpoChico.copyWith(color: t.text3),
              ),
          ],
        ],
      ),
    );
  }
}

class _FilaDeInsignia extends StatelessWidget {
  const _FilaDeInsignia({required this.insignia});
  final InsigniaDeLaPersona insignia;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    final estado = insignia.conseguida
        ? TextosDeRacha.conseguida
        : TextosDeRacha.pendiente;
    return Semantics(
      container: true,
      label: '${insignia.nombre}. $estado. ${insignia.descripcion}',
      child: ExcludeSemantics(
        child: Tarjeta(
          nivel: NivelDeTarjeta.plana,
          child: Row(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Icon(
                insignia.conseguida
                    ? Icons.verified
                    : Icons.lock_outline,
                color: insignia.conseguida ? t.accentTexto : t.text3,
              ),
              const SizedBox(width: Espacio.s3),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      insignia.nombre,
                      style: Tipo.cuerpo.copyWith(
                        color: t.text,
                        fontWeight: FontWeight.w600,
                      ),
                    ),
                    Text(
                      insignia.descripcion,
                      style: Tipo.cuerpoChico.copyWith(color: t.text2),
                    ),
                  ],
                ),
              ),
              const SizedBox(width: Espacio.s2),
              Text(
                estado,
                style: Tipo.cuerpoChico.copyWith(
                  color: insignia.conseguida ? t.accentTexto : t.text3,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
