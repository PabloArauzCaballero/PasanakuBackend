import 'package:aportaya_cliente_grupos/aportaya_cliente_grupos.dart';
import 'package:aportaya_diseno/atomos/iconos_de_marca.dart';
import 'package:aportaya_diseno/moleculas/dato_con_icono.dart';
import 'package:aportaya_diseno/tokens/tokens.dart';
import 'package:flutter/material.dart';

import '../../navegacion/escritorio/corte.dart';
import '../escritorio/grilla_de_tarjetas.dart';
import 'dominio/mis_grupos.dart';
import 'tarjeta_de_mi_grupo.dart';
import 'textos.dart';

/// La pestaña «Grupos» en dos partes (2026-10-20): los que organizo y en los que
/// participo, cada una con su contador contra el tope («Organizás · 1 de 2»). Sin
/// respuesta de los topes, o con tope 0, el contador va sin el «de N». El número sale
/// de la lista que se ve, no de `mis-limites` (UX-M-12): dos fuentes se contradecían.
class SeccionesDeMisGrupos extends StatelessWidget {
  const SeccionesDeMisGrupos({super.key, required this.grupos, this.limites});
  final List<GrupoMio> grupos;
  final MisLimites? limites;

  @override
  Widget build(BuildContext context) {
    final organizo = [
      for (final g in grupos)
        if (g.esOrganizador) g,
    ];
    final participo = [
      for (final g in grupos)
        if (!g.esOrganizador) g,
    ];
    final l = limites;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        _Seccion(
          titulo: TextosPasanaku.seccionOrganizas(
            organizo.length,
            _tope(l?.limiteDeOrganizar),
          ),
          vacio: TextosPasanaku.sinGruposOrganizados,
          grupos: organizo,
        ),
        const SizedBox(height: Espacio.s4),
        _Seccion(
          titulo: TextosPasanaku.seccionParticipas(
            participo.length,
            _tope(l?.limiteDeParticipar),
          ),
          vacio: TextosPasanaku.sinGruposParticipados,
          grupos: participo,
        ),
      ],
    );
  }
}

/// «0 de 0» no dice nada: con tope 0 el porqué lo explica el aviso de abajo.
int? _tope(int? tope) => tope == 0 ? null : tope;

class _Seccion extends StatelessWidget {
  const _Seccion({
    required this.titulo,
    required this.vacio,
    required this.grupos,
  });
  final String titulo;
  final String vacio;
  final List<GrupoMio> grupos;

  @override
  Widget build(BuildContext context) {
    final t = Tokens.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Semantics(
          header: true,
          child: Text(titulo, style: Tipo.titulo3.copyWith(color: t.text)),
        ),
        const SizedBox(height: Espacio.s2),
        if (grupos.isEmpty)
          DatoConIcono(icono: IconosDeMarca.grupos, texto: vacio)
        // H7: en la web de escritorio, las tarjetas en grilla.
        else if (esEscritorio(context))
          GrillaDeTarjetas(
            hijos: [for (final g in grupos) TarjetaDeMiGrupo(grupo: g)],
          )
        else
          for (final g in grupos) ...[
            TarjetaDeMiGrupo(grupo: g),
            const SizedBox(height: Espacio.s3),
          ],
      ],
    );
  }
}
