import 'package:aportaya_diseno/atomos/texto_grande.dart';
import 'package:aportaya_diseno/atomos/boton.dart';
import 'package:aportaya_diseno/atomos/boton_variante.dart';
import 'package:aportaya_diseno/atomos/tono.dart';
import 'package:aportaya_diseno/atomos/chip_estado.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/seccion.dart';
import 'package:aportaya_diseno/moleculas/tarjeta.dart';
import 'package:aportaya_diseno/organismos/estado_de_pantalla.dart';
import 'package:aportaya_diseno/organismos/estado_vacio.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../pasanaku/abrir_mi_grupo.dart';
import '../pasanaku/aporte/dominio/situacion_del_aporte.dart';
import '../pasanaku/dominio/estado_de_mora.dart';
import '../pasanaku/dominio/mis_grupos.dart';
import '../pasanaku/textos.dart';
import 'textos.dart';

/// «Tus pasanakus» en el inicio (2026-10-21): no repite la pestaña Grupos, resume
/// lo que pide atención. Un aviso por grupo que pide algo (tocarlo abre el grupo);
/// si nada pide nada, una línea «todo al día»; sin grupos, cómo entrar a uno.
///
/// R3-13: la cuota por pagar y la deuda salen del estado de aporte de cada grupo con la
/// MISMA prioridad que «mi aporte» (deuda > cuota por pagar > al día). Si falta ese dato de
/// algún grupo, la línea no dice «al día».
class ResumenDePasanakus extends ConsumerWidget {
  const ResumenDePasanakus({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return EstadoDePantalla<List<GrupoMio>>(
      valor: ref.watch(misGruposProvider),
      etiquetaDeCarga: TextosBilletera.cargandoPasanakus,
      mensajeVacio: TextosBilletera.sinPasanakus,
      vacio: (_) => false,
      reintentar: () => ref.invalidate(misGruposProvider),
      exito: (grupos) => _Resumen(grupos: grupos),
    );
  }
}

/// Lo que un grupo le pide a la persona, o `null` si no le pide nada.
String? avisoDe(String estado) => switch (estado) {
  'ACEPTADO_PENDIENTE_FIRMA' => TextosBilletera.avisoFirmar,
  'EN_MORA' => TextosBilletera.avisoAtrasado,
  'SUSPENDIDO' => TextosBilletera.avisoSuspendido,
  _ => null,
};

class _Resumen extends ConsumerWidget {
  const _Resumen({required this.grupos});

  final List<GrupoMio> grupos;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    if (grupos.isEmpty) return const _SinGrupos();
    final avisos = <({GrupoMio grupo, String aviso, Tono tono})>[];
    var sinDato = false;
    for (final g in grupos) {
      final porEstado = avisoDe(g.estado);
      if (porEstado != null) {
        avisos.add((grupo: g, aviso: porEstado, tono: Tono.aviso));
        continue;
      }
      final aporte = ref.watch(estadoDelParticipanteProvider(g.participanteId));
      switch (aporte) {
        case AsyncData(:final value):
          final s = situacionDelAporte(value);
          if (s != SituacionDelAporte.alDia) {
            avisos.add((
              grupo: g,
              aviso: TextosDeSituacion.de(s),
              tono: s == SituacionDelAporte.conDeuda ? Tono.aviso : Tono.info,
            ));
          }
        default:
          sinDato = true;
      }
    }
    if (avisos.isEmpty) {
      final resumen = Text(
        sinDato
            ? TextosBilletera.estasEnGrupos(grupos.length)
            : TextosBilletera.todoAlDia(grupos.length),
        style: Tipo.cuerpo.copyWith(color: t.text),
      );
      final verMisGrupos = Boton(
        texto: TextosBilletera.verMisGrupos,
        variante: BotonVariante.enlace,
        onPressed: () => context.go('/pasanaku'),
      );
      return Panel(
        // UX-M-14: con texto grande, el enlace al lado dejaba el resumen en una
        // rendija y lo partía a mitad de palabra («Está / s en / 1 gr / upo»).
        hijo: esTextoGrande(context)
            ? SizedBox(
                width: double.infinity,
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [resumen, verMisGrupos],
                ),
              )
            : Row(
                children: [
                  Expanded(child: resumen),
                  verMisGrupos,
                ],
              ),
      );
    }
    // H6.S1.M1: con un solo grupo que pide algo, una tarjeta a lo ancho; con dos o más, un
    // carrusel horizontal que deja asomar la siguiente (así se sabe que hay más). Sigue sin
    // listar los grupos que no piden nada (no repite la pestaña Grupos).
    if (avisos.length == 1) {
      final a = avisos.single;
      return _Aviso(grupo: a.grupo, aviso: a.aviso, tono: a.tono);
    }
    final ancho = MediaQuery.sizeOf(context).width * 0.78;
    return SizedBox(
      height: _altoDelCarrusel(context),
      child: ListView.separated(
        scrollDirection: Axis.horizontal,
        itemCount: avisos.length,
        separatorBuilder: (_, _) => const SizedBox(width: Espacio.s2),
        itemBuilder: (_, i) => SizedBox(
          width: ancho.clamp(Espacio.s7 * 5, Espacio.s7 * 8),
          child: _Aviso(
            grupo: avisos[i].grupo,
            aviso: avisos[i].aviso,
            tono: avisos[i].tono,
          ),
        ),
      ),
    );
  }

  /// Alto de una tarjeta con nombre y chip; crece con el tamaño de letra del sistema.
  double _altoDelCarrusel(BuildContext context) =>
      Espacio.s7 * 2 * MediaQuery.textScalerOf(context).scale(1);
}

class _Aviso extends ConsumerWidget {
  const _Aviso({required this.grupo, required this.aviso, required this.tono});

  final GrupoMio grupo;
  final String aviso;
  final Tono tono;

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final t = Tokens.of(context);
    final nombre = grupo.nombre ?? TextosPasanaku.grupoSinNombre;
    return Tarjeta(
      etiqueta: '$nombre, $aviso',
      onTap: () => abrirMiGrupo(context, ref, grupo, nombre: nombre),
      child: Row(
        children: [
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  nombre,
                  style: Tipo.titulo3.copyWith(color: t.text),
                  maxLines: 1,
                  overflow: TextOverflow.ellipsis,
                ),
                const SizedBox(height: Espacio.s1),
                ChipEstado(texto: aviso, tono: tono),
              ],
            ),
          ),
          Icon(IconosDeMarca.seguir, color: t.text3),
        ],
      ),
    );
  }
}

/// Sin grupos todavía: el vacío vende la primera acción (ADR-053, rediseño bancario).
/// Unirse va primero: casi todo el que llega lo hace porque alguien lo invitó.
class _SinGrupos extends StatelessWidget {
  const _SinGrupos();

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
            variante: BotonVariante.primario,
            expandido: true,
            onPressed: () => context.push('/pasanaku/unirse-a-un-grupo'),
          ),
          const SizedBox(height: Espacio.s2),
          Boton(
            texto: TextosBilletera.crearUnGrupo,
            variante: BotonVariante.secundario,
            expandido: true,
            onPressed: () => context.push('/pasanaku/grupos/nuevo'),
          ),
        ],
      ),
    ),
  );
}
